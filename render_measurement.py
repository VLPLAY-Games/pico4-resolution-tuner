"""Parse the latest eye swapchain creation in an individual app's logcat output."""
import re

SWAPCHAIN = re.compile(r'oxr_create_swapchain\(\).*?width:(\d+).*?height:(\d+).*?arraySize:(\d+)')
RECOMMENDED = re.compile(r'Recommended Width=(\d+) Height=(\d+)')

def parse_render_log(log):
    result = {'available': False, 'kind': 'last-created-eye-buffer'}
    for line in log.splitlines():
        m = RECOMMENDED.search(line)
        if m:
            result['recommended'] = [int(m[1]), int(m[2])]
        m = SWAPCHAIN.search(line)
        if m and min(int(m[1]), int(m[2])) >= 256:
            result.update(available=True, width=int(m[1]), height=int(m[2]),
                          layers=int(m[3]), time=' '.join(line.split()[:2]))
    return result
