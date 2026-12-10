package com.gz.xg.controller

import com.gz.xg.annotation.OpLog
import com.gz.xg.base.BaseController
import com.gz.xg.enums.BusinessType
import com.gz.xg.exception.ResponseResult
import com.gz.xg.service.StockInventoryService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("api/inventory")
class StockInventoryController(
    private val service: StockInventoryService
)  : BaseController()
{

    @GetMapping("summary")
    fun summary() : ResponseResult{
        return success(service.inventorySummary())
    }

    @GetMapping("{locId}")
    fun findByLocId(@PathVariable locId: String) : ResponseResult{
        return success(service.findByLocId(locId))
    }

    @GetMapping("tags/{locId}")
    fun findTagByLocId(@PathVariable locId: String) : ResponseResult{
        return success(service.findTagByLocId(locId))
    }

    @GetMapping("tags/byTag/{tagNo}")
    @OpLog(title = "库存", opName = "条码查找", businessType = BusinessType.SELECT)
    fun findTagsByTagNo(@PathVariable tagNo: String): ResponseResult {
        return success(service.findTagsByTagNo(tagNo))
    }

    @GetMapping("tags/byLocCode/{locCode}")
    @OpLog(title = "库存", opName = "库位查找", businessType = BusinessType.SELECT)
    fun findTagsByLocCode(@PathVariable locCode: String): ResponseResult {
        return success(service.findTagsByLocCode(locCode))
    }

    @GetMapping(value = ["tags/byInventoryCode/{pathCode}"])
    @OpLog(title = "库存", opName = "存货编号查找", businessType = BusinessType.SELECT)
    fun findTagsByInventoryCode(
        @PathVariable(required = false) pathCode: String?,
        @RequestParam(required = false) inventoryCode: String?
    ): ResponseResult {
        val targetCode = (pathCode ?: inventoryCode).orEmpty()
        System.err.println("pathCode==$pathCode")
        System.err.println("inventoryCode==$inventoryCode")
        return success(service.findTagsByInventoryCode(targetCode))
    }

}