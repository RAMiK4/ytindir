import contextlib
import http.server
import os
import re
import select
import threading
import time

from yt_dlp.networking import Request
from yt_dlp.networking.exceptions import HTTPError
from yt_dlp.postprocessor.common import PostProcessor
from yt_dlp.utils import PostProcessingError


class SectionDownloadPP(PostProcessor):
    """Announces each --download-sections cut and lets ffmpeg read YouTube's files at full speed.

    YouTube slows a file down to about playback speed unless it is asked for in parts. yt-dlp's own
    downloader does that (http_chunk_size), but cuts are downloaded by ffmpeg, which asks for
    everything at once. So ffmpeg gets a local address, and the parts are read here.
    Has to run in before_dl, the last stage before the download and the first that is per cut.
    """

    def __init__(self, downloader=None, **kwargs):
        super().__init__(downloader)
        self._cuts = 0
        self._server = None

    def run(self, info):
        start, end = info.get('section_start'), info.get('section_end') or info.get('duration')
        if start is None:
            return [], info
        self._cuts += 1
        if self._server:
            self._server.failure = None
        # the app reads this line (CutProgress.kt)
        self.to_screen(f'Cut {self._cuts}: {max(end - start, 0) if end else 0:.3f} seconds')

        if info.get('requested_formats'):
            # the other cuts of the video share the formats
            info['requested_formats'] = [self._through_server(f, info) for f in info['requested_formats']]
        elif info.get('url'):
            info['url'] = self._through_server(info, info)['url']
        return [], info

    def _through_server(self, fmt, info):
        chunk_size = (fmt.get('downloader_options') or {}).get('http_chunk_size')
        if not chunk_size or not re.match(r'https?://', fmt['url']):
            return fmt
        if not self._server:
            try:
                self._server = _ChunkServer(self._downloader)
            except OSError as e:
                self.report_warning(f'The cut may download slowly: {e}')
                return fmt
            self._downloader._pps['post_process'].insert(0, _CompleteCutPP(self._downloader, self._server))
        headers = fmt.get('http_headers') or info.get('http_headers') or {}
        return {**fmt, 'url': self._server.add(fmt['url'], headers, chunk_size)}


class _CompleteCutPP(PostProcessor):
    """Fails a cut whose file stopped half way: ffmpeg keeps what it got and calls it a success."""

    def __init__(self, downloader, server):
        super().__init__(downloader)
        self._server = server

    def run(self, info):
        if self._server.failure:
            # or the next try would take it for a finished cut
            with contextlib.suppress(OSError):
                os.remove(info['filepath'])
            raise PostProcessingError(f'The cut could not be downloaded completely: {self._server.failure}')
        return [], info


class _ChunkServer(http.server.ThreadingHTTPServer):
    daemon_threads = True

    def __init__(self, ydl):
        super().__init__(('127.0.0.1', 0), _ChunkHandler)
        self.ydl = ydl
        self.files = {}
        self.failure = None  # why the current cut's file stopped half way
        # ffmpeg would ask the user's proxy for the local address too
        for name in ('no_proxy', 'NO_PROXY'):
            os.environ[name] = ','.join(filter(None, (os.environ.get(name), '127.0.0.1')))
        threading.Thread(target=self.serve_forever, daemon=True).start()

    def add(self, url, headers, chunk_size):
        path = f'/{os.urandom(16).hex()}'
        self.files[path] = url, headers, chunk_size
        return f'http://127.0.0.1:{self.server_port}{path}'

    def handle_error(self, request, client_address):
        pass  # ffmpeg closes the connection when it has what it needs


class _ChunkHandler(http.server.BaseHTTPRequestHandler):
    RETRIES = 5
    RETRY_SLEEP = 1

    def log_message(self, *args):
        pass  # the output is the download's log

    def do_GET(self):
        if self.path not in self.server.files:
            return self.send_error(404)
        url, headers, chunk_size = self.server.files[self.path]
        asked = re.match(r'bytes=(\d+)-(\d*)$', self.headers.get('Range') or '')
        start = pos = int(asked.group(1)) if asked else 0
        stop = int(asked.group(2)) + 1 if asked and asked.group(2) else None  # until the end when None
        started, failures = False, 0

        while stop is None or pos < stop:
            last = min(pos + chunk_size, stop or float('inf')) - 1
            error = None
            try:
                response = self.server.ydl.urlopen(Request(url, headers={
                    **headers, 'Accept-Encoding': 'identity', 'Range': f'bytes={pos}-{last}'}))
            except Exception as e:
                error = e
            else:
                with contextlib.closing(response):
                    if not started:
                        size = re.search(r'/(\d+)$', response.headers.get('Content-Range') or '')
                        if response.status != 206 or not size:
                            # can't be read in parts: ffmpeg reads it itself, as it would without this
                            self.send_response(302)
                            self.send_header('Location', url)
                            self.end_headers()
                            return
                        size = int(size.group(1))
                        stop = min(stop or size, size)
                        self.send_response(206 if asked else 200)
                        self.send_header('Accept-Ranges', 'bytes')
                        self.send_header('Content-Length', str(stop - start))
                        if asked:
                            self.send_header('Content-Range', f'bytes {start}-{stop - 1}/{size}')
                        self.end_headers()
                        started = True
                    elif response.status != 206:
                        # the whole file again, from its start
                        return self._fail(f'HTTP {response.status} instead of a part of the file')
                    while pos < stop:
                        try:
                            data = response.read(64 * 1024)
                        except Exception as e:
                            error = e
                            break
                        if not data:
                            break
                        data = data[:stop - pos]
                        self.wfile.write(data)
                        pos += len(data)
                        failures = 0
                        if pos > last:
                            break
            if pos > last or (started and pos >= stop):
                continue

            # the part ended early or never came
            failures += 1
            status = error.status if isinstance(error, HTTPError) else None
            if status:
                error.close()
            if failures > self.RETRIES or (status and 400 <= status < 500 and status != 429):
                if started:
                    return self._fail(error or 'the connection was closed')
                return self.send_error(status or 502)
            time.sleep(self.RETRY_SLEEP)

    def _fail(self, reason):
        # ffmpeg may already have the whole cut and be gone
        if not select.select([self.connection], [], [], 0)[0]:
            self.server.failure = str(reason)
