-- Atomic token bucket rate limiter.
-- KEYS[1] = redis key (one key only, so the script is Redis Cluster safe)
-- ARGV[1] = now in millis
-- ARGV[2] = window in millis (time to refill an empty bucket to capacity)
-- ARGV[3] = capacity (max burst = max requests per window)
-- returns { allowed (1/0), remainingWholeTokens, retryAfterSeconds }

local key      = KEYS[1]
local nowMs    = tonumber(ARGV[1])
local windowMs = tonumber(ARGV[2])
local capacity = tonumber(ARGV[3])

-- tokens handed back per millisecond, e.g. capacity 60 / 60s window = 0.001/ms
local refillPerMs = capacity / windowMs

local bucket = redis.call('HMGET', key, 'tokens', 'ts')
local tokens = tonumber(bucket[1])
local lastMs = tonumber(bucket[2])

if tokens == nil or lastMs == nil then
    -- first request for this key: start with a full bucket
    tokens = capacity
    lastMs = nowMs
end

-- lazy refill: no background job, we just credit the elapsed time
local elapsedMs = nowMs - lastMs
if elapsedMs < 0 then
    elapsedMs = 0 -- clock went backwards between instances
end

tokens = math.min(capacity, tokens + elapsedMs * refillPerMs)

local allowed = 0
local retryAfter = 0

if tokens >= 1 then
    tokens = tokens - 1
    allowed = 1
else
    -- millis until the bucket holds one whole token again
    retryAfter = math.ceil(((1 - tokens) / refillPerMs) / 1000)
    if retryAfter < 1 then
        retryAfter = 1
    end
end

-- %.6f keeps the fractional token balance and avoids scientific notation
redis.call('HSET', key, 'tokens', string.format('%.6f', tokens), 'ts', nowMs)
-- an idle bucket is back at capacity after one window, so state past that is worthless
redis.call('PEXPIRE', key, windowMs + 1000)

return { allowed, math.floor(tokens), retryAfter }
