package com.gz.xg.domain.req

import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty

/**
 * U8 旧库存发货出库请求
 */
data class ShipU8StockOutReq(
    @field:NotBlank(message = "发货单号不能为空")
    val shipNo: String = "",

    @field:NotEmpty(message = "U8打标流水号集合不能为空")
    val tagNos: List<String> = emptyList()
)
