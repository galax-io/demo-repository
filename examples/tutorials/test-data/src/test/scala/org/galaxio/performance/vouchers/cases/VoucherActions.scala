package org.galaxio.performance.vouchers.cases

import com.redis.RedisClientPool
import io.gatling.core.Predef._
import io.gatling.core.structure.ChainBuilder
import org.galaxio.gatling.config.SimulationConfig._
import org.galaxio.gatling.redis.RedisActionBuilder._

object VoucherActions {

  private val redis = new RedisClientPool(getStringParam("redisHost"), getIntParam("redisPort"))

  val takeVoucher: ChainBuilder = exec(
    redis.LPOP("vouchers").saveAs("voucher").requestName("Take voucher"),
  )
}
