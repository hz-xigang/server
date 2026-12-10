package com.gz.xg.controller

import com.gz.xg.annotation.OpLog
import com.gz.xg.base.BaseController
import com.gz.xg.enums.BusinessType
import com.gz.xg.exception.ResponseResult
import com.gz.xg.service.U8StockService
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import org.springframework.web.multipart.MultipartFile

/**
 * 用友旧库存控制器（与实时动态库存 StockInventory 独立）。
 */
@RestController
@RequestMapping("api/u8/stock")
class U8StockController(
    private val service: U8StockService
) : BaseController() {

    /**
     * Excel 批量导入用友旧库存（重复数据累加数量）。
     */
    @PostMapping("import")
    @OpLog(title = "用友旧库存", opName = "Excel导入", businessType = BusinessType.IMPORT)
    fun importExcel(@RequestParam("file") file: MultipartFile): ResponseResult {
        return success(service.importExcel(file))
    }

    /**
     * 按 ERP 单号和库位 ID（均可为空）查询用友旧库存列表。
     */
    @GetMapping("list")
    fun list(
        @RequestParam(required = false) erpOrderNo: String?,
        @RequestParam(required = false) locId: String?
    ): ResponseResult {
        return success(service.list(erpOrderNo, locId))
    }

    /**
     * 分页查询用友旧库存（占位空方法）。
     */
    @PostMapping("page")
    fun page(): ResponseResult {
        return success(service.page())
    }
}
