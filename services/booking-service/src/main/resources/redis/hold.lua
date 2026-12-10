-- Hold every requested seat or change nothing.
-- A seat key owned by this user's previous hold is not "taken"; the new hold replaces it.
-- KEYS[1] holdinfo key, KEYS[2] userhold key, KEYS[3..] seat keys to acquire.
-- ARGV: newHoldId, ttlSeconds, holdInfoJson, oldHoldId, oldHoldInfoKey, old seat keys...

local newHoldId = ARGV[1]
local ttl = tonumber(ARGV[2])
local infoJson = ARGV[3]
local oldHoldId = ARGV[4]
local oldInfoKey = ARGV[5]

local taken = {}
for i = 3, #KEYS do
    local current = redis.call('GET', KEYS[i])
    if current and current ~= oldHoldId then
        taken[#taken + 1] = KEYS[i]
    end
end
if #taken > 0 then
    return table.concat(taken, ',')
end

for i = 3, #KEYS do
    redis.call('SET', KEYS[i], newHoldId, 'EX', ttl)
end

if oldHoldId ~= '' then
    for i = 6, #ARGV do
        if redis.call('GET', ARGV[i]) == oldHoldId then
            redis.call('DEL', ARGV[i])
        end
    end
    if oldInfoKey ~= '' then
        redis.call('DEL', oldInfoKey)
    end
end

redis.call('SET', KEYS[1], infoJson, 'EX', ttl)
redis.call('SET', KEYS[2], newHoldId, 'EX', ttl)
return ''
