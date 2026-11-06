-- Atomic sliding-window rate limiter.
-- KEYS[1] = redis key (one key only, so the script is Redis Cluster safe)
-- ARGV[1] = now in millis, ARGV[2] = window in millis
-- ARGV[3] = max requests allowed, ARGV[4] = unique member for this request
-- returns { allowed (1/0), remaining, retryAfterSeconds }

local key      = KEYS[1]
local nowMs    = tonumber(ARGV[1])
local windowMs = tonumber(ARGV[2])
local maxReq   = tonumber(ARGV[3])
local member   = ARGV[4]

redis.call('ZREMRANGEBYSCORE', key, '-inf', nowMs - windowMs)

local count = redis.call('ZCARD', key)

if count >= maxReq then
    local oldest = redis.call('ZRANGE', key, 0, 0, 'WITHSCORES')
    local retryAfter = 1
    if oldest[2] then
        retryAfter = math.ceil((tonumber(oldest[2]) + windowMs - nowMs) / 1000)
        if retryAfter < 1 then
            retryAfter = 1
        end
    end
    -- keep the key alive so the window can drain
    redis.call('PEXPIRE', key, windowMs + 1000)
    return { 0, 0, retryAfter }
end

redis.call('ZADD', key, nowMs, member)
redis.call('PEXPIRE', key, windowMs + 1000)

return { 1, maxReq - count - 1, 0 }
