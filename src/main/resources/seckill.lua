-- Voucher ID
local voucherId = ARGV[1]
-- User ID
local userId = ARGV[2]

-- Stock key
local stockKey = 'seckill:stock:' .. voucherId
-- Key of the set holding users who already ordered this voucher
local orderKey = 'seckill:order:' .. voucherId
-- Check the stock (a missing key means the stock was never loaded into Redis)
local stock = tonumber(redis.call('get', stockKey))
if (not stock or stock <= 0) then
    return 1 -- Insufficient stock
end
-- Check whether the user has already ordered
if (redis.call('sismember', orderKey, userId) == 1) then
    return 2 -- Duplicate order
end
-- Deduct the stock
redis.call('incrby', stockKey, -1)
-- Record the user in this voucher's order set
redis.call('sadd', orderKey, userId)
return 0
