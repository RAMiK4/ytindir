"""
YTindir: Instagram posts and reels, read as a logged-out visitor first even with an Instagram
account in the cookies.

With an account yt-dlp reads a post only from the media info API, which:
- gives H.264 video only up to 720p 30fps (the higher qualities are VP9/AV1 there), while the
  website's logged-out version of the same post has 1080p and more, 60fps, in H.264
- is often answered "HTTP Error 401: Unauthorized" while the account is still logged in
- makes every download a request with the account, which Instagram counts towards logging it out
So a post is read the way it is without cookies (no Instagram cookies, yt-dlp's own browser) where
yt-dlp can (with browser impersonation), and only when that doesn't work (a private account's post, an age-restricted one...) with the account:
the website's media info API, then the app's.
"""

import uuid

from yt_dlp.extractor.instagram import InstagramIE, _id_to_pk
from yt_dlp.networking.exceptions import HTTPError
from yt_dlp.utils import ExtractorError, filter_dict, traverse_obj
from yt_dlp.utils.networking import random_user_agent


class YTindirInstagramIE(InstagramIE, plugin_name='ytindir'):
    _APP_API = 'https://i.instagram.com/api/v1'
    _IOS_APP_ID = '124024574287414'
    _IOS_USER_AGENT = (
        'Instagram 361.0.0.35.82 (iPhone14,5; iOS 17_6; en_US; en; '
        'scale=3.00; 1170x2532; 674117118)')
    # a newer iPhone app, and the Android app (its own app id)
    _IOS_NEW_USER_AGENT = (
        'Instagram 410.1.0.28.91 (iPhone16,2; iOS 18_6; en_US; en; '
        'scale=3.00; 1290x2796; 851218512)')
    _ANDROID_APP_ID = '567067343352427'
    _ANDROID_USER_AGENT = (
        'Instagram 410.0.0.53.71 Android (34/14; 480dpi; 1080x2400; vivo; V2309A; PD2309; '
        'qcom; en_US; 851218633)')

    def _instagram_cookies(self):
        return [c for c in self.cookiejar if 'instagram.com' in (c.domain or '')]

    def _as_visitor(self, url):
        """The post as without cookies: none of Instagram's cookies, yt-dlp's own User-Agent."""
        saved = self._instagram_cookies()
        for c in saved:
            try:
                self.cookiejar.clear(domain=c.domain, path=c.path, name=c.name)
            except KeyError:
                pass
        headers = self._downloader.params.setdefault('http_headers', {})
        login_ua = headers.get('User-Agent')
        headers['User-Agent'] = random_user_agent()
        try:
            self._real_initialize()
            return super()._real_extract(url)
        finally:
            headers['User-Agent'] = login_ua
            # cookies Instagram gave the visitor go, the account's come back
            for c in self._instagram_cookies():
                try:
                    self.cookiejar.clear(domain=c.domain, path=c.path, name=c.name)
                except KeyError:
                    pass
            for c in saved:
                self.cookiejar.set_cookie(c)

    def _app_media_info(self, video_id):
        # cookies saved by a browser can belong to www.instagram.com only: the app API needs them too
        for name, morsel in self._get_cookies('https://www.instagram.com/').items():
            self._set_cookie('.instagram.com', name, morsel.value)
        return traverse_obj(self._download_json(
            f'{self._APP_API}/media/{_id_to_pk(video_id)}/info/', video_id,
            'Downloading video info (app)', headers={
                'User-Agent': self._IOS_USER_AGENT,
                'X-IG-App-ID': self._IOS_APP_ID,
                'Accept': '*/*',
            }), ('items', 0, {dict}))

    def _ios_app_headers(self, full, user_agent=None, app_id=None):
        """
        The headers of the iPhone app. [full] adds what the app itself sends (its capabilities,
        device and session ids, the account's ids and CSRF token from the cookies), without the
        website's Origin: a website login read as the app is answered "something went wrong"
        when it looks like neither.
        """
        headers = {
            'User-Agent': user_agent or self._IOS_USER_AGENT,
            'X-IG-App-ID': app_id or self._IOS_APP_ID,
            'Accept': '*/*',
        }
        if not full:
            return headers
        cookies = self._get_cookies('https://www.instagram.com/')

        def cookie(name):
            return cookies[name].value if name in cookies else None

        return filter_dict({
            **headers,
            'Accept-Language': 'en-US',
            'X-Ads-Opt-Out': '1',
            'X-Bloks-Is-Panorama-Enabled': 'true',
            'X-FB-Connection-Type': 'wifi',
            'X-FB-HTTP-Engine': 'Liger',
            'X-IG-App-Locale': 'en_US',
            'X-IG-Device-Locale': 'en_US',
            'X-IG-Mapped-Locale': 'en_US',
            'X-IG-Capabilities': '36r/F/8=',
            'X-IG-Connection-Type': 'WiFi',
            'X-IG-Bandwidth-Speed-KBPS': '0.000',
            'X-IG-Timezone-Offset': '0',
            'X-IG-WWW-Claim': '0',
            'X-Pigeon-Session-Id': str(uuid.uuid4()),
            'X-Tigon-Is-Retry': 'False',
            'X-Whatsapp': '0',
            'X-CSRFToken': cookie('csrftoken'),
            'X-MID': cookie('mid'),
            'X-IG-Device-ID': cookie('ig_did'),
            'X-IG-Family-Device-ID': cookie('ig_did'),
            'IG-Intended-User-Id': cookie('ds_user_id'),
            'IG-U-DS-User-ID': cookie('ds_user_id'),
        })

    def _app_api_extract(self, url):
        """
        The post from the app's API (YTindir's app audio), tried with the iPhone app's own headers,
        then with only its user agent and app id, then as yt-dlp sends them; what Instagram answered
        to each when none gives the post.
        """
        video_id = self._match_valid_url(url).group('id')
        # cookies saved by a browser can belong to www.instagram.com only: the app API needs them too
        for name, morsel in self._get_cookies('https://www.instagram.com/').items():
            self._set_cookie('.instagram.com', name, morsel.value)
        failures = []
        pk = _id_to_pk(video_id)
        for name, base, headers in (
            ('iPhone', self._APP_API, self._ios_app_headers(True)),
            ('new iPhone', self._APP_API, self._ios_app_headers(True, self._IOS_NEW_USER_AGENT)),
            ('Android', self._APP_API, self._ios_app_headers(True, self._ANDROID_USER_AGENT, self._ANDROID_APP_ID)),
            ('iPhone on www', 'https://www.instagram.com/api/v1', self._ios_app_headers(True)),
            ('plain', self._APP_API, self._ios_app_headers(False)),
        ):
            try:
                data = self._download_json(
                    f'{base}/media/{pk}/info/', video_id,
                    f'Downloading video info (app, {name})', headers=headers)
            except ExtractorError as e:
                failures.append(f'{name}: ' + (f'HTTP {e.cause.status}' if isinstance(e.cause, HTTPError) else (e.msg or type(e).__name__)[:80]))
                continue
            item = traverse_obj(data, ('items', 0, {dict}))
            if item:
                # (YTindir reads this line for its download log)
                self.to_screen(f'YTindir app API: answered as {name}' + (f' ({"; ".join(failures)} before)' if failures else ''))
                return self._extract_product(item)
            answer = ', '.join(f'{k}={str(v)[:60]}' for k, v in (data or {}).items() if k != 'items') or 'nothing'
            failures.append(f'{name}: {answer}')
        raise ExtractorError(f'The app API gave no post ({"; ".join(failures)})', expected=True)

    def _real_extract(self, url):
        if not self._is_logged_in:
            return super()._real_extract(url)

        # the app's API (YTindir's app audio): its own answer, with what went wrong when it fails
        if not self._is_web_app:
            return self._app_api_extract(url)

        # (with app_id=ios the app's own answer is what's wanted: YTindir's app audio)
        # yt-dlp reads a post logged out only with browser impersonation (curl_cffi), which the
        # phone's yt-dlp doesn't have: without it the visitor's try only costs requests and time
        if self._is_web_app and self._can_impersonate:
            try:
                return self._as_visitor(url)
            except ExtractorError as e:
                self.report_warning(f'Not available to a logged-out visitor ({e.msg}), using the account in the cookies')

        try:
            # yt-dlp's own way with the account (the website's media info API)
            return super()._real_extract(url)
        except ExtractorError as e:
            if not (isinstance(e.cause, HTTPError) and e.cause.status in (401, 403)):
                raise
            refusal = e

        # the website's API refused the account: the app's API with it
        if self._is_web_app:
            try:
                item = self._app_media_info(self._match_valid_url(url).group('id'))
                if item:
                    return self._extract_product(item)
            except ExtractorError as e:
                self.report_warning(f'The app\'s API failed too: {e.msg}')
        raise refusal
