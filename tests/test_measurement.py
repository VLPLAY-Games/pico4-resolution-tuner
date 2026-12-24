import sys
import unittest
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from render_measurement import parse_render_log
from pico_tuner import Device

class MeasurementTests(unittest.TestCase):
    def test_latest_eye_buffer_excludes_tiny_auxiliary_texture(self):
        data = '''12-24 20:53:22.790 I OVRPlugin: View: Recommended Width=1504 Height=1504 SampleCount=1
12-24 20:53:22.959 E APxrRuntime: oxr_create_swapchain(), createInfo->width:1504, createInfo->height:1504, createInfo->arraySize:2
12-24 20:53:28.021 E APxrRuntime: oxr_create_swapchain(), createInfo->width:1808, createInfo->height:1808, createInfo->arraySize:2
12-24 20:53:28.023 E APxrRuntime: oxr_create_swapchain(), createInfo->width:1, createInfo->height:1, createInfo->arraySize:1'''
        result = parse_render_log(data)
        self.assertTrue(result['available'])
        self.assertEqual((result['width'], result['height']), (1808, 1808))
        self.assertEqual(result['recommended'], [1504, 1504])
        self.assertEqual(result['time'], '12-24 20:53:28.021')

    def test_stopped_app_is_reported_without_adb_failure(self):
        device = Device.__new__(Device)
        device.shell = lambda command: ''
        result = device.measure('com.beatgames.beatsaber')
        self.assertFalse(result['available'])
        self.assertIn('не запущено', result['reason'])

    def test_no_measurement_does_not_claim_property_value(self):
        result = parse_render_log('getprop width:1920 height:1920')
        self.assertFalse(result['available'])
        self.assertNotIn('width', result)
