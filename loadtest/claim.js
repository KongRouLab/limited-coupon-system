import http from 'k6/http';
import { check, fail } from 'k6';
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';

const accounts = Number(__ENV.ACCOUNTS || 40);
const stock = Number(__ENV.STOCK || 10);
const base = __ENV.BASE_URL;
const activity = __ENV.ACTIVITY_ID;
const runId = __ENV.RUN_ID;
const tokens = JSON.parse(open('/fixtures/tokens.json'));
const queued = new Counter('claims_queued');
const soldOut = new Counter('claims_sold_out');

export const options = {
  scenarios: {
    contention: { executor: 'per-vu-iterations', vus: accounts, iterations: 1, maxDuration: '1m' },
  },
  thresholds: {
    checks: ['rate==1'],
    claims_queued: ['count==' + stock],
    claims_sold_out: ['count==' + (accounts - stock)],
    'http_req_duration{name:claim}': ['p(95)<3000'],
  },
};

export default function () {
  const index = exec.vu.idInTest - 1;
  const headers = { Authorization: 'Bearer ' + tokens[index], 'Idempotency-Key': runId + '-' + index };
  const response = http.post(base + '/api/activities/' + activity + '/claims', null,
    { headers, tags: { name: 'claim' }, responseCallback: http.expectedStatuses(202, 409) });
  if (response.status !== 202 && response.status !== 409) fail('領券收到非預期 HTTP ' + response.status);
  const status = response.json('status');
  const accepted = response.status === 202 && status === 'QUEUED';
  const exhausted = response.status === 409 && status === 'SOLD_OUT';
  queued.add(accepted ? 1 : 0);
  soldOut.add(exhausted ? 1 : 0);
  check(response, { '受理或售罄': () => accepted || exhausted });
  if (accepted) {
    const event = response.json('eventId');
    const replay = ['POST', base + '/api/activities/' + activity + '/claims', null,
      { headers, tags: { name: 'replay' } }];
    for (const result of http.batch([replay, replay, replay, replay])) {
      check(result, { '同鍵並行重送得到相同事件': r => Boolean(event) && r.status === 202 && r.json('eventId') === event });
    }
  }
}
