package org.galaxio.performance.demo.showcase.storage

import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.storage._
import org.galaxio.performance.demo.showcase._

/** Customer sessions that live longer than one run, kept with Picatinny's `SessionStorage`.
  *
  * Virtual users add records with `current.save("customerId", "Authorization")`, and the next run feeds them to returning
  * customers from `previous`. One saved record:
  *
  * {{{
  * { "customerId": "customer-584a93be-5bcb-442a-8b1b-1ee3cd611355", "Authorization": "Bearer eyJhbGciOi..." }
  * }}}
  */
class CustomerSessions(backend: StorageBackend) {

  /** What the previous run saved; empty on the first run. An empty storage cannot feed a scenario, so check `size` first. */
  val previous: SessionStorage = SessionStorage(backend).load()

  val current: SessionStorage = SessionStorage(backend)

  /** Keeps the sessions of this run for the next one. `JdbcStorageBackend` adds rows to the saved ones, so they go first. */
  def replacePrevious(): Unit =
    if (current.size > 0) {
      backend.clear()
      backend.save(current.toFeeder)
    }
}

object CustomerSessions {

  /** `sessionStore` chooses the Picatinny backend:
    *
    * {{{
    * file      ->  target/checkout-sessions.json
    * redis     ->  key gatling:auth:storage
    * postgres  ->  table gatling_session_storage
    * }}}
    */
  def fromConfig(): CustomerSessions =
    new CustomerSessions(
      getStringParam("sessionStore") match {
        case "file"     => JsonFileBackend("target/checkout-sessions.json")
        case "redis"    => RedisBackend(redisHost, redisPort)
        case "postgres" => JdbcStorageBackend(dbUrl, username = dbUser, password = dbPassword)
        case other      =>
          throw new IllegalArgumentException(s"Unknown sessionStore '$other'. Allowed values: file, redis, postgres")
      },
    )
}
