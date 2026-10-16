package com.gz.xg.service

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper
import com.baomidou.mybatisplus.extension.plugins.pagination.Page
import cn.afterturn.easypoi.excel.ExcelExportUtil
import cn.afterturn.easypoi.excel.entity.ExportParams
import com.gz.xg.UserContext
import com.gz.xg.base.BaseService
import com.gz.xg.domain.dto.StockCheckExportDto
import com.gz.xg.domain.entity.LocArchive
import com.gz.xg.domain.entity.StockCheck
import com.gz.xg.domain.entity.StockCheckTag
import com.gz.xg.domain.req.AddStockCheck
import com.gz.xg.domain.search.StockCheckSearch
import com.gz.xg.domain.view.VProdTag
import com.gz.xg.exception.WebException
import com.gz.xg.mapper.VProTagMapper
import com.gz.xg.service.plus.LocArchivePlusService
import com.gz.xg.service.plus.StockCheckPlusService
import com.gz.xg.service.plus.StockCheckTagPlusService
import com.gz.xg.service.plus.StockInventoryPlusService
import com.gz.xg.util.DateUtil
import com.gz.xg.util.IdUtil
import jakarta.servlet.http.HttpServletResponse
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.annotation.Transactional
import org.springframework.transaction.support.TransactionTemplate
import java.math.BigDecimal
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 扫描盘点业务服务，负责库位盘点记录生成及查询。
 */
@Service
class StockCheckService(
    private val plusService: StockCheckPlusService,
    private val stockCheckTagPlusService: StockCheckTagPlusService,
    private val sysSequenceService: SysSequenceService,
    private val locArchivePlusService: LocArchivePlusService,
    private val vProTagMapper: VProTagMapper,
    private val stockInventoryPlusService: StockInventoryPlusService,
    private val transactionManager: PlatformTransactionManager
) : BaseService() {

    /**
     * PDA扫描库位并扫描条码提交盘点记录。
     */
    fun add(req: AddStockCheck): String {
        val tagNos = req.tagNos.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (tagNos.isEmpty()) {
            throw WebException("扫描条码列表不能为空")
        }

        // 1. 校验库位
        val locArchive = if (!req.locId.isNullOrBlank()) {
            locArchivePlusService.getById(req.locId)
        } else {
            locArchivePlusService.getOne(
                LambdaQueryWrapper<LocArchive>().eq(LocArchive::getLocCode, req.locCode.trim())
            )
        }

        if (locArchive != null && locArchive.status == "禁用") {
            throw WebException("该库位已禁用")
        }

        // 2. 确定有效仓库编码：优先传入，空仓库默认 "01"
        val effectiveWarehouseCode = req.warehouseCode?.trim().takeIf { !it.isNullOrBlank() } ?: "01"

        val locCode = locArchive?.locCode ?: req.locCode.trim()
        val locId = locArchive?.id

        // 3. 查出条码元数据（从 v_prodTag 获取存货编码、存货名称、规格、数量、工单号等）
        val vProdTags = vProTagMapper.selectList(
            LambdaQueryWrapper<VProdTag>().`in`(VProdTag::getTagNo, tagNos)
        ).associateBy { it.tagNo }

        // 从库存补齐 u8Batch 批次信息（若有）
        val inventoryBatchMap = stockInventoryPlusService.listByTagNos(tagNos)
            .associateBy({ it.tagNo }, { it.u8Batch })

        val checkId = IdUtil.generateId()
        val receiptNo = sysSequenceService.generateStockCheck()
        val (userId, username, _) = UserContext.require()
        val now = LocalDateTime.now()

        var totalQty = BigDecimal.ZERO

        // 构建明细实体
        val tagEntities = tagNos.map { tagNo ->
            val tagInfo = vProdTags[tagNo]
            val qty = tagInfo?.qty ?: BigDecimal.ONE
            totalQty = totalQty.add(qty)

            StockCheckTag().apply {
                this.id = IdUtil.generateId()
                this.pId = checkId
                this.tagNo = tagNo
                this.inventoryCode = tagInfo?.inventoryCode
                this.inventoryName = tagInfo?.inventoryName
                this.customerCode = tagInfo?.customerCode
                this.specs = tagInfo?.spec
                this.qty = qty
                this.unit = null
                this.u8Batch = inventoryBatchMap[tagNo]
                this.prodOrderId = tagInfo?.prodOrderId
                this.createTime = now
                this.deleted = 0
            }
        }

        // 4. 构建主表实体
        val stockCheck = StockCheck().apply {
            this.id = checkId
            this.receiptNo = receiptNo
            this.warehouseCode = effectiveWarehouseCode
            this.locCode = locCode
            this.locId = locId
            this.tagCount = tagNos.size
            this.qty = totalQty
            this.userId = userId
            this.username = username
            this.createTime = now
            this.deleted = 0
            this.remark = req.remark
        }

        // 5. 事务原子落库
        TransactionTemplate(transactionManager).execute {
            plusService.save(stockCheck)
            stockCheckTagPlusService.saveBatch(tagEntities)
        }

        return receiptNo
    }

    /**
     * 分页查询库位盘点记录。
     */
    fun page(search: StockCheckSearch, current: Long, size: Long): Map<String, Any> {
        val page = Page<StockCheck>(current, size)
        DateUtil.initBaseSearch(search)
        search.endDate = search.endDate?.let { DateUtil.strAddDays(it) }

        val wrapper = LambdaQueryWrapper<StockCheck>()
            .like(!search.no.isNullOrBlank(), StockCheck::getReceiptNo, search.no)
            .like(!search.locCode.isNullOrBlank(), StockCheck::getLocCode, search.locCode)
            .eq(!search.warehouseCode.isNullOrBlank(), StockCheck::getWarehouseCode, search.warehouseCode)
            .between(StockCheck::getCreateTime, search.startDate, search.endDate)
            .eq(StockCheck::getDeleted, 0)
            .orderByDesc(StockCheck::getCreateTime)

        val pageObj = plusService.page(page, wrapper)
        return hashMapOf(
            "total" to pageObj.total,
            "records" to pageObj.records
        )
    }

    /**
     * 按盘点记录主表ID查询条码明细列表。
     */
    fun listTags(pId: String): List<StockCheckTag> {
        if (pId.isBlank()) return emptyList()
        return stockCheckTagPlusService.listByPId(pId)
    }

    /**
     * 导出指定盘点记录明细 Excel(供U8核对)。
     * 表头只需盘点单号、库位、日期；明细列为存货名称、客户编码、规格型号、数量。
     */
    fun export(id: String, response: HttpServletResponse) {
        if (id.isBlank()) {
            throw WebException("请指定盘点单ID或单号")
        }
        val stockCheck = plusService.getById(id)
            ?: plusService.getOne(LambdaQueryWrapper<StockCheck>().eq(StockCheck::getReceiptNo, id))
            ?: throw WebException("未找到对应的盘点记录")

        val tags = stockCheckTagPlusService.listByPId(stockCheck.id)

        val dateStr = stockCheck.createTime?.format(DateTimeFormatter.ofPattern("yyyy-MM-dd")) ?: ""
        val title = "盘点单号: ${stockCheck.receiptNo}    库位: ${stockCheck.locCode}    日期: $dateStr"

        val exportList = tags.map { tag ->
            StockCheckExportDto(
                tag.inventoryName ?: "",
                tag.customerCode ?: "",
                tag.specs ?: "",
                tag.qty ?: BigDecimal.ZERO,
                stockCheck.locCode ?: ""
            )
        }

        val exportParams = ExportParams(title, "盘点明细")
        val workbook = ExcelExportUtil.exportExcel(exportParams, StockCheckExportDto::class.java, exportList)

        val fileName = URLEncoder.encode("盘点明细_${stockCheck.receiptNo}.xls", StandardCharsets.UTF_8.name())
        response.characterEncoding = "UTF-8"
        response.setHeader("Content-Type", "application/vnd.ms-excel")
        response.setHeader("Content-Disposition", "attachment;filename=$fileName")

        response.outputStream.use { out ->
            workbook.write(out)
            out.flush()
        }
        workbook.close()
    }

    /**
     * 批量逻辑删除盘点记录及其关联的条码明细。
     */
    @Transactional(rollbackFor = [Exception::class])
    fun changeDeleteByIds(ids: List<String>) {
        if (ids.isEmpty()) return
        changeDel(
            plusService.baseMapper,
            StockCheck::getDeleted,
            1
        ) { `in`(StockCheck::getId, ids) }

        changeDel(
            stockCheckTagPlusService.baseMapper,
            StockCheckTag::getDeleted,
            1
        ) { `in`(StockCheckTag::getPId, ids) }

        log.info("批量软删除盘点记录及明细成功: ids={}", ids)
    }

    /**
     * 单个逻辑删除盘点记录及其关联的条码明细。
     */
    @Transactional(rollbackFor = [Exception::class])
    fun changeDeleteById(id: String) {
        changeDeleteByIds(listOf(id))
    }
}
