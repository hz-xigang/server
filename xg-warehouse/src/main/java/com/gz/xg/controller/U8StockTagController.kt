package com.gz.xg.controller

import com.gz.xg.annotation.OpLog
import com.gz.xg.base.BaseController
import com.gz.xg.domain.req.AddU8StockTagReq
import com.gz.xg.enums.BusinessType
import com.gz.xg.exception.ResponseResult
import com.gz.xg.service.U8StockTagService
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RestController

/**
 * U8 旧库存打标控制器。
 */
@RestController
@RequestMapping("api/u8/stock/tag")
class U8StockTagController(
    private val service: U8StockTagService
) : BaseController() {

    /**
     * 新增 U8 打标单。
     */
    @PostMapping("add")
    @OpLog(title = "U8打标", opName = "新增打标", businessType = BusinessType.INSERT)
    fun add(@Valid @RequestBody req: AddU8StockTagReq): ResponseResult {
        return success(service.add(req))
    }
}
