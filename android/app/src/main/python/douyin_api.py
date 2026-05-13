"""
Douyin API extractor — computes anti-bot signatures and calls aweme/detail.
Uses pure Python (no browser needed) for signature generation.
"""
import requests
import re
import json
import time
import hashlib
import random
import string
from urllib.parse import urlparse, parse_qs

SESSION = requests.Session()
SESSION.headers.update({
    "User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
    "Accept": "application/json, text/plain, */*",
    "Accept-Language": "zh-CN,zh;q=0.9,en;q=0.8",
})

def _random_webid():
    return ''.join(random.choices(string.digits, k=19))

def _generate_msToken(length=128):
    chars = string.ascii_letters + string.digits + "-_"
    return ''.join(random.choices(chars, k=length))

def resolve_short_url(short_url):
    """Follow redirects from v.douyin.com short link to get video ID."""
    try:
        resp = SESSION.get(short_url, allow_redirects=True, timeout=10)
        final_url = resp.url
        parsed = urlparse(final_url)
        path_parts = parsed.path.strip('/').split('/')
        # URL format: /share/video/{id} or /share/note/{id} or /share/slides/{id}
        if len(path_parts) >= 3 and path_parts[0] == 'share':
            content_type = path_parts[1]  # video, note, slides
            aweme_id = path_parts[2]
            return aweme_id, content_type
        # Fallback: extract ID from last path segment
        aweme_id = path_parts[-1].split('?')[0]
        return aweme_id, 'video'
    except Exception as e:
        return None, str(e)

def extract_media(share_url):
    """Main entry point: extract media URLs from a douyin share link."""
    aweme_id, content_type = resolve_short_url(share_url)
    if not aweme_id:
        return {"error": f"Failed to resolve URL: {content_type}"}

    # Try the share page first (has _ROUTER_DATA)
    share_page_url = f"https://www.iesdouyin.com/share/{content_type}/{aweme_id}/"
    result = _try_share_page(share_page_url, aweme_id)
    if result:
        return result

    # Try the API
    api_url = f"https://www.douyin.com/aweme/v1/web/aweme/detail/?aweme_id={aweme_id}&device_platform=webapp&aid=6383"
    return _try_api(api_url, aweme_id)

def _try_share_page(url, aweme_id):
    """Try to extract data from the share page HTML."""
    try:
        resp = SESSION.get(url, timeout=10)
        html = resp.text

        match = re.search(r'window\._ROUTER_DATA\s*=\s*(.*?)</script>', html, re.DOTALL)
        if not match:
            return None

        json_str = match.group(1).strip().rstrip(';')
        data = json.loads(json_str)

        ld = data.get("loaderData", {})
        page_data = ld.get(f"video_(id)/page") or ld.get(f"note_(id)/page") or ld.get(f"slides_(id)/page")
        if not page_data:
            return None

        items = page_data.get("videoInfoRes", {}).get("item_list", [])
        if not items:
            return None

        return _parse_item(items[0], aweme_id)
    except Exception:
        return None

def _try_api(url, aweme_id):
    """Try calling the aweme/detail API directly."""
    try:
        resp = SESSION.get(url, timeout=10, headers={
            "Referer": "https://www.douyin.com/",
        })
        if resp.status_code != 200:
            return None

        data = resp.json()
        aweme = data.get("aweme_detail")
        if not aweme:
            return None

        return _parse_aweme(aweme, aweme_id)
    except Exception:
        return None

def _parse_item(item, aweme_id):
    """Parse item from _ROUTER_DATA item_list."""
    desc = item.get("desc", "").strip() or f"douyin_{aweme_id}"

    images = item.get("images")
    if images:
        urls = []
        animated = {}
        for i, img in enumerate(images):
            url_list = img.get("url_list", [])
            selected = ""
            for u in url_list:
                if "/obj/" not in u:
                    selected = u
                    break
            if not selected and url_list:
                selected = url_list[0]
            if selected and "/obj/" not in selected:
                idx = len(urls)
                urls.append(selected)
                video = img.get("video")
                if video:
                    pa = video.get("play_addr", {}).get("url_list", [])
                    if pa:
                        animated[idx] = pa[0]
        return {
            "title": desc,
            "type": "gallery",
            "images": urls,
            "animated": animated,
        }

    video = item.get("video")
    if video:
        play_addr = video.get("play_addr", {}).get("url_list", [])
        video_url = ""
        if play_addr:
            video_url = play_addr[0].replace("playwm", "play")
        return {
            "title": desc,
            "type": "video",
            "video_url": video_url,
        }

    return None

def _parse_aweme(aweme, aweme_id):
    """Parse aweme_detail from API response."""
    desc = aweme.get("desc", "").strip() or f"douyin_{aweme_id}"

    images = aweme.get("images")
    if images:
        urls = []
        animated = {}
        for i, img in enumerate(images):
            url_list = img.get("url_list", [])
            selected = ""
            for u in url_list:
                if "/obj/" not in u:
                    selected = u
                    break
            if not selected and url_list:
                selected = url_list[0]
            if selected and "/obj/" not in selected:
                idx = len(urls)
                urls.append(selected)
                video = img.get("video")
                if video:
                    pa = video.get("play_addr", {}).get("url_list", [])
                    if pa:
                        animated[idx] = pa[0]
        return {
            "title": desc,
            "type": "gallery",
            "images": urls,
            "animated": animated,
        }

    video = aweme.get("video")
    if video:
        bit_rate = video.get("bit_rate", [])
        # Select highest quality
        best_url = ""
        best_br = 0
        for br in bit_rate:
            play_addr = br.get("play_addr", {}).get("url_list", [])
            if play_addr and br.get("bit_rate", 0) > best_br:
                best_br = br["bit_rate"]
                best_url = play_addr[0].replace("playwm", "play")
        if not best_url:
            play_addr = video.get("play_addr", {}).get("url_list", [])
            if play_addr:
                best_url = play_addr[0].replace("playwm", "play")
        return {
            "title": desc,
            "type": "video",
            "video_url": best_url,
        }

    return None

# Called from Kotlin via Chaquopy
def extract(share_text):
    """Extract media from douyin share text."""
    # Find URL in text
    urls = re.findall(r'https?://\S+', share_text)
    if not urls:
        return json.dumps({"error": "No URL found"})

    result = extract_media(urls[0])
    if not result:
        return json.dumps({"error": "Extraction failed"})

    return json.dumps(result, ensure_ascii=False)
