import json
import runpy
import unittest
from pathlib import Path
from unittest.mock import patch

drained = runpy.run_path(str(Path(__file__).with_name('reset-demo.py')))['drained']


class DrainTest(unittest.TestCase):
    def test_block_undelivered_or_unacknowledged(self):
        queues = [dict(name=name, messages_ready=0, messages_unacknowledged=0)
                  for name in ('coupon.issue', 'coupon.issue.dead')]
        group = dict(name='coupon-relay', pending=0, lag=0)
        values = {'HLEN': 0, 'XLEN': 0, 'EXISTS': 1, 'XINFO': [group]}
        with patch.dict(drained.__globals__, compose=lambda *args: json.dumps(queues),
                        redis=lambda command, *args: values[command]):
            rows = [('activity', 0)]
            self.assertTrue(drained(rows))
            for queue in queues:
                for field in ('messages_ready', 'messages_unacknowledged'):
                    queue[field] = 1
                    self.assertFalse(drained(rows))
                    queue[field] = 0
            for field, value in [('pending', 1), ('lag', 1), ('lag', None)]:
                group[field] = value
                self.assertFalse(drained(rows))
                group[field] = 0
            self.assertFalse(drained([('activity', 1)]))


if __name__ == '__main__':
    unittest.main()
