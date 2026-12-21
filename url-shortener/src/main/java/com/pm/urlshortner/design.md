Design URL shortener

Requirements-> Convert long url to short url , which involves redirecting, caching ( faster), non blocking analytics, distributed rate limiting (Redis +LUA)

I built a backend URL shortener in Java 17, Spring Boot 3, PostgreSQL (Flyway), and Redis, packaged with Docker Compose, Swagger UI, and Actuator health checks

1) Short code URL's why bcs instead of hashing the URL which risks collision and require DB retry loops, I used a PostgreSQL code sequence (url_code_sequence) starting at 100000 do avoid duplication ( same output for 2 diff input), and encoded with Base62(0-9, A-z, a-z), that guarantees collision free codes in O(1)- 7 characters alone hold ~3.5 trillion URL's, I also support optional custom alias ( blocking /Api, /actuator..) and expiration timestamps

2) Fast redirects and caching ( Get /short code) - I am returning 302 found instead of 301 so browser don't permanent cache the redirect and bypass our analytics check, to avoid hammering the db. for hot links , I implemented Redis cache aside pattern with TTL
First request: Cache MISS → PostgreSQL lookup → Save in Redis.
Remaining requests: Cache HIT → Get URL from Redis.
aligned to link's expiry and evict (Cache evict) Redis key on delete so deleted link never server stales redirects ( api got loaded with 10000 Api requests , and using caching it avoid db burden and faster the query ) ( so when u make 302 temporary redirect so subsequent request reaches our backend, if u use 301 permanent so even if u delete that url , user sees stale old redirect link)

3) Non blocking analytics (@Async)
to keep redirect latency low , so user clicks the link , our application does 2 things
*) redirect user to original url
*)record analytics about the click
Analytics might include number of clicks, Ip address, Browser info, referring website, daily visitors, unique visitors , problem is what if Saving analytics to db takes 200ms ? the user has to wait longer if analytics processing happens synchronously
@Async - allows a method to execute in separate background thread instead of thread waiting to finish , basically Asynchronous processing (main thread redirect without waiting for analytics) (background thread save click analytics) so the user don't have to wait for analytics processing
1) use @EnableAsync [ enable asynchronous execution] on a config class
2)create a Analytics service @Async which saves analytics to db , and then call it in redirect flow, spring execute in background

[ imp- @Async should be called from spring managed bean proxy (AOP self invocation by passes the proxy and execute sync) , not through self invocation within same class, also need to config bounded thread pool(mainatining a reusable collection of worker threads eg 5 workers and limited queue , we can config, max pool, core pool size and queue capacity , if filled rejection policy) in prod]

extract string before tomcat recycles HttpServletRequest 9 which contain Ip address, headers etc) you should not pass original Http servlet req into an async background task and access sit later instead extract the required info immediately, then pass this independent values to your async services as a string , (immutable) so bg task can safely use them without depending on or original req object

Ip address (visitor's ) needs to be hashed and stored in db we can use HMAA-SHA 256 and SQL aggregation ( daily clicks and unique visitors) 
encryption- which is reversible using key, protects confidentiality (eg: AES)
hashing -irreversible, produces one way digest (eg: SHA256 , BCrypt) here we could have used SHA256 but Ip address are limited possible values and can be guessed by attackers ( dictionary or brute force attack)
instead, we use HMAC- SHA 256 keyed hashing mechanism instead of only hashing use a secret key IP address + secret key+HMAC-SHA256-hash (key rotation) and Ip based counting is approximate not exact count bcs 2 person can use same Wi-Fi then they will have same Ip

4)Distributed rate Limiting- bot make 10000 request for get {short code} api db , memory, CPU overload. Rate limiting controls how many request clients can make within a specific window eg 5req/min, once the limit is reached the Api returns 429 too many requests retry after 30
we can implement - OncePerRequestFilter custom logic once per request within that window
http req-> rate limit filter(extract Ip and identify API bucket)-> Redis+LUA script (Automatically increment request counter and check limits) -> allowed?-> continue filter chain :->limit exceeded (return 429 many req)
so instead of putting it on every controller you can filter , implement once for multiple end points
why redis-> so if we have 3 services and we hit 3services together -> if we use java counter it will take totally 15 instances instead Redis uses a shared counter (Redis db.)
so all instances access the same redis counter for given ip and Api bucket eg:rate_limit:create:192.168.1.10 → 5 (req limit for redirect url)( this comes from filter 
rate_limit:read:192.168.1.10 → 20 (create short code url) so without Redis u may need to create a logic separately for all, it acts as storage engine and execution /req count
Lua script -Runs Redis commands (INCR, EXPIRE, TTL) atomically and can check the limit.
OncePerRequestFilter-Intercepts incoming HTTP requests, selects the correct bucket, calls the Lua script, and allows or rejects the request.

lets understand by eg
1) req - POST api/urls
step1- OncePerRequestFilter (take clients Ip ,req type, Redis key (pattern {rate_limit:reqtype:{ip}}
step2-LUA script-executes inside Redis
INCR-increment counter
EXPIRE-set 60 s expiry
TTL-get remaining time
step3-Redis -stores the counter (rate_limit:create:192.168.1.10 → 1)
step4 - java filter-controller

java-all-projects/url-shortener at main · yashaswinibl5-source/java-all-projects

#Java #SpringBoot #redis #luascript #cache #urlshortner #BackendDevelopment #LearningInPublic4)
