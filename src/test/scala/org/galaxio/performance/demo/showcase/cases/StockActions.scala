package org.galaxio.performance.demo.showcase.cases

import com.redis.RedisClientPool
import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.redis.RedisActionBuilder._

object StockActions {

  // Picatinny runs Redis commands as scenario steps for state that virtual users share. They stay out of the
  // Gatling statistics unless `requestName` names them.
  def reserveStock(redis: RedisClientPool): ChainBuilder =
    exec(redis.SETNX("stock:#{region}", "1000").requestName("Redis SETNX stock"))
      .exec(redis.DECRBY("stock:#{region}", "#{quantity}").requestName("Redis DECRBY stock"))
}
