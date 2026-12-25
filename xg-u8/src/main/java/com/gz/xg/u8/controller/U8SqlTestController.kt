package com.gz.xg.u8.controller

import com.gz.xg.base.BaseController
import com.gz.xg.exception.ResponseResult
import com.gz.xg.u8.service.U8SqlService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

/**
 * U8 原生 SQL / 存储过程临时测试控制器（免 Token 校验）。
 */
@RestController
@RequestMapping("/api/u8/sql/test")
class U8SqlTestController(
    private val u8SqlService: U8SqlService
) : BaseController() {

    /**
     * 测试 GetBatchProperty 存储过程查询（默认写死测试参数，也支持传参覆盖）。
     */
    @GetMapping("/batchProperty")
    fun testGetBatchProperty(
        @RequestParam(defaultValue = "01024956") cinvcode: String,
        @RequestParam(defaultValue = "20261210001") cbatch: String
    ): ResponseResult {
        val result = u8SqlService.getBatchProperty(cinvcode, cbatch)
        return success(
            mapOf(
                "cinvcode" to cinvcode,
                "cbatch" to cbatch,
                "originPosition" to result
            )
        )
    }
}
