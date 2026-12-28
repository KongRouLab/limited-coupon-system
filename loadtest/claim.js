import http from 'k6/http';
import { check, fail } from 'k6';
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';

const accounts = Number(__ENV.ACCOUNTS || 40);
const stock = Number(__ENV.STOCK || 10);
const rate = Number(__ENV.CLAIMS_PER_SECOND || 0);
const base = __ENV.BASE_URL;
const activity = __ENV.ACTIVITY_ID;
const runId = __ENV.RUN_ID;
const tokens = JSON.parse(open('/fixtures/tokens.json'));
const queued = new Counter('claims_queued');
const soldOut = new Counter('claims_sold_out');
const expectedIssued = rate ? accounts : stock;

const scenario = rate
  ? {
      executor: 'constant-arrival-rate',
      rate,
      timeUnit: '1s',
      duration: __ENV.LOAD_SECONDS + 's',
      preAllocatedVUs: Math.min(accounts, rate * 4),
      maxVUs: accounts,
    }
  : { executor: 'per-vu-iterations', vus: accounts, iterations: 1, maxDuration: '1m' };

export const options = {
  scenarios: { claims: scenario },
  summaryTrendStats: ['avg', 'min', 'med', 'max', 'p(90)', 'p(95)', 'p(99)'],
  thresholds: {
    checks: ['rate==1'],
    http_req_failed: ['rate==0'],
    http_reqs: ['count==' + (rate ? accounts : accounts + stock * 4)],
    claims_queued: ['count==' + expectedIssued],
    claims_sold_out: ['count==' + (accounts - expectedIssued)],
    'http_req_duration{name:claim}': ['p(95)<3000'],
  },
};

function field(response, name) {
  try { return response.json(name); }
  catch { return undefined; }
}

export default function () {
  const index = exec.scenario.iterationInTest;
  // 固定速率在結束邊界可能多排一輪，只對備妥帳號的輪次送請求。
  if (index >= tokens.length) return;
  const headers = {
    Authorization: 'Bearer ' + tokens[index],
    'Idempotency-Key': runId + '-' + index,
  };
  const response = http.post(base + '/api/activities/' + activity + '/claims', null, {
    headers,
    tags: { name: 'claim' },
    responseCallback: http.expectedStatuses(202, 409),
  });
  const status = field(response, 'status');
  const accepted = response.status === 202 && status === 'QUEUED';
  const exhausted = response.status === 409 && status === 'SOLD_OUT';
  if (__ENV.LOAD_DEMO === '1') {
    const label = accepted ? 'queued' : exhausted ? 'sold' : 'error';
    console.log('@demo claim ' + label + ' ' + response.timings.duration + ' ' + Date.now());
  }
  if (response.status !== 202 && response.status !== 409)
    fail('領券收到非預期 HTTP ' + response.status);
  queued.add(accepted ? 1 : 0);
  soldOut.add(exhausted ? 1 : 0);
  check(response, { 受理或售罄: () => accepted || exhausted });
  if (accepted && !rate) {
    const event = response.json('eventId');
    const replay = [
      'POST',
      base + '/api/activities/' + activity + '/claims',
      null,
      { headers, tags: { name: 'replay' } },
    ];
    for (const result of http.batch([replay, replay, replay, replay])) {
      const same = Boolean(event) && result.status === 202 && field(result, 'eventId') === event;
      if (__ENV.LOAD_DEMO === '1') console.log('@demo replay ' + Number(same));
      check(result, { 同鍵並行重送得到相同事件: () => same });
    }
  }
}
