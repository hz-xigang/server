package com.gz.xg.controller

import com.gz.xg.annotation.OpLog
import com.gz.xg.base.BaseController
import com.gz.xg.domain.req.ShipU8StockOutReq
import com.gz.xg.enums.BusinessType
import com.gz.xg.exception.ResponseResult
import com.gz.xg.service.U8StockOutService
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * U8 旧库存出库控制器。
 */
@RestController
@RequestMapping("api/u8/stock/out")
class U8StockOutController(
    private val service: U8StockOutService
) : BaseController() {

    /**
     * 扫码校验 U8 打标流水号并返回明细（用于旧库存发货出库）。
     */
    @GetMapping("checkTag")
    fun checkTag(
        @RequestParam tagNo: String,
        @RequestParam shipNo: String
    ): ResponseResult {
        return success(service.checkTagByShip(tagNo, shipNo))
    }

    /**
     * U8 旧库存发货出库。
     */
    @PostMapping("add")
    @OpLog(title = "U8旧库存出库", opName = "旧库存发货出库", businessType = BusinessType.INSERT)
    fun add(@Valid @RequestBody req: ShipU8StockOutReq): ResponseResult {
        return success(service.addByShip(req))
    }
}
