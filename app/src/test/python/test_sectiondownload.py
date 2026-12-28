"""Run with: python -m unittest discover -s app/src/test/python"""
import io
import os
import sys
import types
import unittest
import urllib.error
import urllib.request
from unittest import mock

PLUGIN = os.path.join(os.path.dirname(__file__), '../../main/assets/yt_dlp_plugins/sectionmerge/yt_dlp_plugins/postprocessor')


class PostProcessor:
    def __init__(self, downloader=None):
        self._downloader = downloader

    def to_screen(self, text):
        self._downloader.lines.append(text)


class HTTPError(Exception):
    def __init__(self, status):
        super().__init__(f'HTTP Error {status}')
        self.status = status

    def close(self):
        pass


# yt-dlp isn't installed where the tests run
MODULES = {name: types.ModuleType(name) for name in (
    'yt_dlp', 'yt_dlp.networking', 'yt_dlp.networking.exceptions', 'yt_dlp.postprocessor', 'yt_dlp.postprocessor.common', 'yt_dlp.utils')}
MODULES['yt_dlp.networking'].Request = lambda url, headers: types.SimpleNamespace(url=url, headers=headers)
MODULES['yt_dlp.networking.exceptions'].HTTPError = HTTPError
MODULES['yt_dlp.postprocessor.common'].PostProcessor = PostProcessor
MODULES['yt_dlp.utils'].PostProcessingError = type('PostProcessingError', (Exception,), {})
with mock.patch.dict(sys.modules, MODULES):
    sys.path.insert(0, os.path.abspath(PLUGIN))
    import sectiondownload as sd

FILE = bytes(range(256)) * 10  # 2560 bytes


class Downloader:
    """Serves FILE; `answers` are what the first requests get instead: an error, or how many bytes come."""

    def __init__(self, *answers):
        self.answers, self.ranges, self.lines = list(answers), [], []
        self._pps = {'post_process': []}

    def urlopen(self, request):
        self.ranges.append(request.headers['Range'])
        first, last = map(int, request.headers['Range'][6:].split('-'))
        answer = self.answers.pop(0) if self.answers else None
        if isinstance(answer, Exception):
            raise answer
        response = io.BytesIO(FILE[first:last + 1][:answer])
        response.status, response.headers = 206, {'Content-Range': f'bytes {first}-{last}/{len(FILE)}'}
        return response


class SectionDownloadTest(unittest.TestCase):
    def setUp(self):
        patches = mock.patch.object(sd._ChunkHandler, 'RETRY_SLEEP', 0), mock.patch.dict(os.environ)
        for patch in patches:
            patch.start()
            self.addCleanup(patch.stop)

    def cut(self, ydl, chunk_size=1000):
        info = {'section_start': 60, 'section_end': 150, 'url': 'https://yt/a', 'downloader_options': {'http_chunk_size': chunk_size}}
        pp = sd.SectionDownloadPP(ydl)
        pp.run(info)
        self.addCleanup(lambda: pp._server and (pp._server.shutdown(), pp._server.server_close()))
        return info['url']

    def read(self, url, start=0):
        request = urllib.request.Request(url, headers={'Range': f'bytes={start}-'})
        with urllib.request.build_opener(urllib.request.ProxyHandler({})).open(request, timeout=10) as response:
            return response.read()

    def test_file_is_asked_for_in_parts(self):
        ydl = Downloader()
        self.assertEqual(self.read(self.cut(ydl), 100), FILE[100:])
        self.assertEqual(ydl.ranges, ['bytes=100-1099', 'bytes=1100-2099', 'bytes=2100-2559'])
        self.assertEqual(ydl.lines, ['Cut 1: 90.000 seconds'])

    def test_broken_connections_go_on_where_they_stopped(self):
        ydl = Downloader(HTTPError(503), 300, OSError('reset'))
        self.assertEqual(self.read(self.cut(ydl)), FILE)
        self.assertEqual(ydl.ranges[:4], ['bytes=0-999', 'bytes=0-999', 'bytes=300-1299', 'bytes=300-1299'])

    def test_refused_file(self):
        with self.assertRaises(urllib.error.HTTPError) as e:
            self.read(self.cut(Downloader(HTTPError(403))))
        self.assertEqual(e.exception.code, 403)
        e.exception.close()

    def test_half_a_cut_is_an_error(self):
        ydl = Downloader(None, HTTPError(403))
        with self.assertRaises(Exception):
            self.read(self.cut(ydl))
        with self.assertRaises(sd.PostProcessingError):
            ydl._pps['post_process'][0].run({'filepath': '/nonexistent'})

    def test_only_youtube_goes_through_it(self):
        self.assertEqual(self.cut(Downloader(), chunk_size=None), 'https://yt/a')

    def test_other_cuts_keep_the_addresses(self):
        fmt = {'url': 'https://yt/a', 'downloader_options': {'http_chunk_size': 1000}}
        info = {'section_start': 0, 'section_end': 9, 'requested_formats': [fmt, {'url': 'https://other/b'}]}
        pp = sd.SectionDownloadPP(Downloader())
        pp.run(info)
        self.addCleanup(lambda: (pp._server.shutdown(), pp._server.server_close()))
        self.assertEqual(fmt['url'], 'https://yt/a')
        self.assertTrue(info['requested_formats'][0]['url'].startswith('http://127.0.0.1:'))
        self.assertEqual(info['requested_formats'][1]['url'], 'https://other/b')

    def test_not_a_cut(self):
        ydl = Downloader()
        info = {'url': 'https://yt/a', 'downloader_options': {'http_chunk_size': 1000}}
        sd.SectionDownloadPP(ydl).run(info)
        self.assertEqual((info['url'], ydl.lines), ('https://yt/a', []))


if __name__ == '__main__':
    unittest.main()
