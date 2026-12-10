-- Delete a seat key only when its value is still this hold.
-- A plain DEL is unsafe: the hold may have expired and another customer may own the key now.
-- KEYS: seat keys. ARGV: holdId, holdinfo key, userhold key.

local holdId = ARGV[1]
for i = 1, #KEYS do
    if redis.call('GET', KEYS[i]) == holdId then
        redis.call('DEL', KEYS[i])
    end
end
redis.call('DEL', ARGV[2])
if redis.call('GET', ARGV[3]) == holdId then
    redis.call('DEL', ARGV[3])
end
return 1
