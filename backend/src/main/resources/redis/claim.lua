-- stock, 每帳號的領取紀錄, 待轉送 Stream 均屬於同一個活動。
local account, retryKey, activity = ARGV[1], ARGV[2], ARGV[3]
local claimType = redis.call('TYPE', KEYS[2]).ok
if claimType ~= 'none' and claimType ~= 'hash' then return 'INVALID_STOCK' end

local claimed = redis.call('HLEN', KEYS[2])
local eventType = redis.call('TYPE', KEYS[3]).ok
if eventType ~= 'none' and eventType ~= 'stream' then return 'INVALID_STOCK' end
-- Phase 4 保留所有事件。Phase 5 若要裁剪，須先建立可查核的完成紀錄。
if redis.call('XLEN', KEYS[3]) ~= claimed then return 'INVALID_STOCK' end

local previous = redis.call('HGET', KEYS[2], account)
if previous then
    local key, event = string.match(previous, '^([^:]+):(%d+%-%d+)$')
    if not key or #redis.call('XRANGE', KEYS[3], event, event, 'COUNT', 1) ~= 1 then
        return 'INVALID_STOCK'
    end
    if key == retryKey then return 'QUEUED:' .. event end
    return 'ALREADY_CLAIMED'
end

local time = redis.call('TIME')
local now = tonumber(time[1]) * 1000000 + tonumber(time[2])
if now < tonumber(ARGV[4]) then return 'UPCOMING' end
if now >= tonumber(ARGV[5]) then return 'ENDED' end
if ARGV[7] ~= 'READY' then return 'UNAVAILABLE' end

if redis.call('TYPE', KEYS[1]).ok ~= 'string' then return 'INVALID_STOCK' end
local raw = redis.call('GET', KEYS[1])
if raw ~= '0' and not string.match(raw, '^[1-9]%d*$') then return 'INVALID_STOCK' end
local remaining = tonumber(raw)
if remaining + claimed ~= tonumber(ARGV[6]) then return 'INVALID_STOCK' end
if remaining == 0 then return 'SOLD_OUT' end

-- Lua 執行錯誤不會回滾。先驗證鍵，再對寫入失敗清理已建立的資料。
local event = redis.pcall('XADD', KEYS[3], '*', 'activityId', activity, 'accountId', account)
if type(event) == 'table' then return 'UNAVAILABLE' end
local saved = redis.pcall('HSET', KEYS[2], account, retryKey .. ':' .. event)
if type(saved) == 'table' then
    redis.call('XDEL', KEYS[3], event)
    return 'UNAVAILABLE'
end
local decremented = redis.pcall('DECR', KEYS[1])
if type(decremented) == 'table' then
    redis.call('HDEL', KEYS[2], account)
    redis.call('XDEL', KEYS[3], event)
    return 'UNAVAILABLE'
end
return 'QUEUED:' .. event
