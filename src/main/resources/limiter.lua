local key = KEYS[1]
local window = tonumber(ARGV[1]) -- time window (second)
local limit = tonumber(ARGV[2]) -- Maximum number of requests allowed within the time window
local now = tonumber(ARGV[3]) -- current timestamp (millisecond)

if not window or not limit or not now then
	return redis.error_reply("Invalid input parameters")
end

window = window * 1000 -- unit: millisecond

-- Remove entries outside the current time window
-- Redis command ZREMRANGEBYSCORE: Removes members from a sorted set whose
-- scores fall within the specified range.
-- Remove all request records with scores in the range [0, now - window).
-- Here, now is the current timestamp, window is the window duration,
-- 0 is the minimum score, and now - window is the upper boundary for
-- entries outside the current time window. This removes all expired entries.
redis.call('ZREMRANGEBYSCORE', key, 0, now - window)

-- Get the number of requests within the current time window
-- Redis command ZCARD: Returns the number of members in the sorted set.
-- Since entries outside the time window have already been removed,
-- the number of members directly represents the number of requests
-- within the current time window.
local current = redis.call('ZCARD', key)

-- If the number of requests within the current time window is less than
-- the maximum number of requests allowed within the time window
if current < limit then
	-- Add the current request:
	-- Use the millisecond timestamp plus a random number as the member,
	-- and use the timestamp as the score
	math.randomseed(now)
	local random = math.random(1000000)
	redis.call('ZADD', key, now, now .. '-' .. random)
	-- Update the expiration time
	redis.call('EXPIRE', key, window / 1000)

	return current + 1
else
	-- If the number of requests within the current time window is greater
	-- than or equal to the maximum number of requests allowed,
	-- the current request should be rate-limited.
	-- Return 0 to indicate that the request has been rate-limited.
	return 0
end