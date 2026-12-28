import io
import json
import os
import runpy
import tempfile
import unittest
from contextlib import redirect_stdout
from pathlib import Path
from unittest.mock import patch

prepare = runpy.run_path(str(Path(__file__).with_name('demo-accounts.py')))['main']


class AccountsTest(unittest.TestCase):
    def test_reuse_and_refresh(self):
        requests = []

        def respond(request, timeout):
            requests.append(request)
            response = io.BytesIO(json.dumps(dict(accessToken='example', expiresIn=900)).encode())
            response.status = 201 if request.full_url.endswith('/register') else 200
            response.headers = {'Set-Cookie': 'refresh=rotated; HttpOnly'}
            return response

        with tempfile.TemporaryDirectory() as directory, patch.dict(os.environ, DEMO_DIR=directory), \
                patch.dict(prepare.__globals__, urlopen=respond):
            def run(count, activity):
                with redirect_stdout(io.StringIO()) as output:
                    prepare('http://localhost', 'test', count, activity, directory)
                    if activity:
                        self.assertEqual(len(json.loads(output.getvalue())), count)

            run(300, '')
            self.assertEqual(len(requests), 600)
            requests.clear()
            run(1, 'first')
            run(300, 'second')
            self.assertEqual([r.full_url.split('/')[-1] for r in requests], ['first', 'second'])
            cache = Path(directory, 'sessions.json')
            pool = json.loads(cache.read_text())
            pool[0].update(until=0, refresh='previous')
            cache.write_text(json.dumps(pool))
            run(1, 'third')
            self.assertTrue(requests[-2].full_url.endswith('/auth/refresh'))
            self.assertEqual(requests[-2].get_header('Cookie'), 'refresh=previous')
            self.assertEqual(json.loads(cache.read_text())[0]['refresh'], 'rotated')


if __name__ == '__main__':
    unittest.main()
