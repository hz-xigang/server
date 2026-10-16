package com.gz.xg.controller

import com.gz.xg.annotation.OpLog
import com.gz.xg.base.BaseController
import com.gz.xg.domain.dto.PrepOrderDto
import com.gz.xg.domain.search.PrepOrderSearch
import com.gz.xg.enums.BusinessType
import com.gz.xg.exception.ResponseResult
import com.gz.xg.service.PrepOrderDetailService
import com.gz.xg.service.PrepOrderService
import org.springframework.web.bind.annotation.*

/**
 * @module 备料单
 */
@RestController
@RequestMapping("api/prep/order")
class PrepOrderController(
    private val service: PrepOrderService,
    private val detailService: PrepOrderDetailService
) : BaseController() {


    @PostMapping("")
    @OpLog(title = "备料单管理", opName = "新增备料单", businessType = BusinessType.INSERT)
    fun add(@RequestBody prepOrderDto: PrepOrderDto) : ResponseResult{
        service.add(prepOrderDto)
        return success()
    }

    /**
     * 分页读取
     */
    @PostMapping("page")
    fun page(
        @RequestParam("page") current: Long,
        @RequestParam("size") size: Long,
        @RequestBody search: PrepOrderSearch,
    ) : ResponseResult{
        return success(service.page(current,size,search))
    }

    @GetMapping("")
    fun list() : ResponseResult {
        return success(service.list())
    }

    @GetMapping("search")
    fun search(@RequestParam(required = false) erpOrderNo: String?): ResponseResult {
        return success(service.listByErpOrderNo(erpOrderNo))
    }

    @GetMapping("detail")
    fun listByPId(@RequestParam pId: String): ResponseResult {
        return success(detailService.listByPid(pId))
    }

    @DeleteMapping("batch")
    @OpLog(title = "备料单管理", opName = "批量删除备料单", businessType = BusinessType.DELETE)
    fun dropByIds(@RequestBody ids: List<String>): ResponseResult {
        service.changeDeleteByIds(ids)
        return success()
    }

    @DeleteMapping("{id}")
    @OpLog(title = "备料单管理", opName = "删除备料单", businessType = BusinessType.DELETE)
    fun dropById(@PathVariable id: String): ResponseResult {
        service.changeDeleteById(id)
        return success()
    }

}
