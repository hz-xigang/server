package com.gz.xg.controller

import com.gz.xg.annotation.OpLog
import com.gz.xg.base.BaseController
import com.gz.xg.domain.req.AddStockCheck
import com.gz.xg.domain.search.StockCheckSearch
import com.gz.xg.enums.BusinessType
import com.gz.xg.exception.ResponseResult
import com.gz.xg.service.StockCheckService
import jakarta.servlet.http.HttpServletResponse
import jakarta.validation.Valid
import org.springframework.web.bind.annotation.*

/**
 * 盘点管理控制器，提供PDA库位盘点提交、后台分页查询、明细查看及Excel导出接口。
 */
@RestController
@RequestMapping("api/stock/check")
class StockCheckController(
    private val service: StockCheckService
) : BaseController() {

    /**
     * PDA扫码提交库位盘点记录。
     */
    @PostMapping(value = ["", "add"])
    @OpLog(title = "盘点管理", opName = "库位盘点", businessType = BusinessType.INSERT)
    fun add(@Valid @RequestBody req: AddStockCheck): ResponseResult {
        return success(service.add(req))
    }

    /**
     * 后台分页查询库位盘点记录。
     */
    @PostMapping("page")
    fun page(
        @RequestBody search: StockCheckSearch,
        @RequestParam(value = "page", defaultValue = "1") current: Long,
        @RequestParam(value = "size", defaultValue = "15") size: Long
    ): ResponseResult {
        return success(service.page(search, current, size))
    }

    /**
     * 查询指定盘点记录关联的条码明细列表。
     */
    @GetMapping("tags/{id}")
    fun listTags(@PathVariable("id") id: String): ResponseResult {
        return success(service.listTags(id))
    }

    /**
     * 导出指定盘点记录明细 Excel(供U8核对)。
     * 表头为成品仓月盘点表；明细列为：存货编码、存货名称、客户编码、规格型号、数量、库位。
     */
    @GetMapping("export/{id}")
    fun export(
        @PathVariable("id") id: String,
        response: HttpServletResponse
    ) {
        service.export(id, response)
    }

    @GetMapping("export")
    fun exportByQuery(
        @RequestParam("id") id: String,
        response: HttpServletResponse
    ) {
        service.export(id, response)
    }

    /**
     * 批量导出多张盘点记录明细 Excel(供U8核对)。
     * 采用 POST Body 传递 ID 列表，彻底避免 URL 超长限制。
     */
    @PostMapping("export/batch")
    fun exportBatch(
        @RequestBody ids: List<String>,
        response: HttpServletResponse
    ) {
        service.exportBatch(ids, response)
    }

    /**
     * 批量软删除盘点记录。
     */
    @DeleteMapping("batch")
    @OpLog(title = "盘点管理", opName = "批量删除盘点记录", businessType = BusinessType.DELETE)
    fun dropByIds(@RequestBody ids: List<String>): ResponseResult {
        service.changeDeleteByIds(ids)
        return success()
    }

    /**
     * 单个软删除盘点记录。
     */
    @DeleteMapping("{id}")
    @OpLog(title = "盘点管理", opName = "删除盘点记录", businessType = BusinessType.DELETE)
    fun dropById(@PathVariable id: String): ResponseResult {
        service.changeDeleteById(id)
        return success()
    }
}
