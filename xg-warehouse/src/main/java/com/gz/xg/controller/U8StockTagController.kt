package com.gz.xg.controller

import com.gz.xg.annotation.OpLog
import com.gz.xg.base.BaseController
import com.gz.xg.domain.req.AddU8StockTagReq
import com.gz.xg.enums.BusinessType
import com.gz.xg.exception.ResponseResult
import com.gz.xg.service.U8StockTagService
import jakarta.validation.Valid
import org.springframework.http.HttpHeaders
import org.springframework.http.MediaType
import org.springframework.http.ResponseEntity
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PathVariable
import org.springframework.web.bind.annotation.PostMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.RequestParam
import org.springframework.web.bind.annotation.RestController
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * U8 旧库存打标控制器。
 */
@RestController
@RequestMapping("api/u8/stock/tag")
class U8StockTagController(
    private val service: U8StockTagService
) : BaseController() {

    /**
     * 新增 U8 打标单并返回条码标签 PDF。
     */
    @PostMapping("add")
    @OpLog(title = "U8打标", opName = "新增打标", businessType = BusinessType.INSERT)
    fun add(@Valid @RequestBody req: AddU8StockTagReq): Any {
        val pdfBytes = service.add(req)
        return if (pdfBytes != null) {
            val fileName = "u8StockTag_${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))}.pdf"
            ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"$fileName\"")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdfBytes)
        } else {
            success()
        }
    }

    /**
     * 查询 U8 旧库存打标单列表（含明细）。
     */
    @GetMapping("list")
    fun list(
        @RequestParam(required = false) tagNo: String?,
        @RequestParam(required = false) erpOrderNo: String?,
        @RequestParam(required = false) startDate: String?,
        @RequestParam(required = false) endDate: String?
    ): ResponseResult {
        return success(service.list(tagNo, erpOrderNo, startDate, endDate))
    }

    /**
     * 补打 U8 旧库存条码标签 PDF。
     */
    @GetMapping("reprint/{id}")
    @OpLog(title = "U8打标", opName = "补打标签", businessType = BusinessType.OTHER)
    fun reprint(
        @PathVariable id: String,
        @RequestParam(value = "tempId", required = false) tempId: String?
    ): ResponseEntity<ByteArray> {
        val pdfBytes = service.reprint(id, tempId)
        val fileName = "u8StockTag_reprint_${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))}.pdf"
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"$fileName\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(pdfBytes)
    }
}
