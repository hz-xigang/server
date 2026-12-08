package com.gz.xg.service

import com.gz.xg.UserContext
import com.gz.xg.base.BaseService
import com.gz.xg.config.resource.StaticYmlConfig
import com.gz.xg.domain.dto.ProdTagDto
import com.gz.xg.domain.entity.PrintLog
import com.gz.xg.domain.entity.ProdOrder
import com.gz.xg.domain.entity.ProdTag
import com.gz.xg.domain.mapstruct.ProdTagMapStruct
import com.gz.xg.domain.search.ProdTagSearch
import com.gz.xg.domain.view.VProdTag
import com.gz.xg.domain.view.VStockTag
import com.gz.xg.exception.WebException
import com.gz.xg.mapper.PrintLogMapper
import com.gz.xg.report.ProdTagReport
import com.gz.xg.service.plus.*
import com.gz.xg.util.IdUtil
import org.springframework.stereotype.Service
import org.springframework.transaction.PlatformTransactionManager
import org.springframework.transaction.TransactionDefinition
import org.springframework.transaction.support.DefaultTransactionDefinition
import java.io.File
import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * 纸箱标签服务，负责标签生成、按生产单查询以及扫码校验。
 */
@Service
class ProdTagService(
    private val prodTagPlusService: ProdTagPlusService,
    private val productionOrderPlusService: ProductionOrderPlusService,
    private val sysSequenceService: SysSequenceService,
    private val prodTagMapStruct: ProdTagMapStruct,
    private val palletTagPlusService: PalletTagPlusService,
    private val stockInTagPlusService: StockInTagPlusService,
    private val stockInventoryPlusService: StockInventoryPlusService,
    private val prodOrderService: ProdOrderService,
    private val fileTempPlusService: FileTempPlusService,
    private val staticYmlConfig: StaticYmlConfig,
    private val pmt: PlatformTransactionManager,
    private val printLogMapper: PrintLogMapper,
    private val shipOrderPlusService: ShipOrderPlusService,
    private val shipOrderDetailPlusService: ShipOrderDetailPlusService,
    private val transferOrderPlusService: TransferOrderPlusService,
    private val transferOrderDetailPlusService: TransferOrderDetailPlusService,
    private val prepOrderPlusService: PrepOrderPlusService,
    private val prepOrderDetailPlusService: PrepOrderDetailPlusService,
    private val prepRecordPlusService: PrepRecordPlusService,
    private val shipRecordPlusService: ShipRecordPlusService,
    private val transferRecordPlusService: TransferRecordPlusService
) : BaseService() {

    /**
     * 新增纸箱标签，生成标签号并打印标签。
     * @return PDF 字节数组（如果配置了模板），否则返回 null
     */
    fun add(dto: ProdTagDto): ByteArray? {
        return batchAdd(dto, 1)
    }

    /**
     * 批量新增纸箱标签，按指定张数生成标签号并合并打印多页标签。
     * @param dto 标签物料信息
     * @param count 打印张数
     * @return 多页合并后的 PDF 字节数组（如果配置了模板），否则返回 null
     */
    fun batchAdd(dto: ProdTagDto, count: Int): ByteArray? {
        val printCount = if (count <= 0) 1 else count

        val prodOrder = productionOrderPlusService.findById(dto.prodOrderId)
            ?: throw WebException("关联的生产单不存在")

        val userInfo = UserContext.require()

        // 1. 在事务外一次性申请批量流水号（内部基于 CAS 乐观锁 + 重试保证高并发不冲突，且不占用长事务锁）
        val tagNos = sysSequenceService.generateCartons(printCount)

        val effectiveTempId = dto.tempId?.takeIf { it.isNotBlank() } ?: prodOrder.tempId

        val def = DefaultTransactionDefinition().apply {
            propagationBehavior = TransactionDefinition.PROPAGATION_REQUIRED
        }
        val status = pmt.getTransaction(def)

        val prodTagList = mutableListOf<ProdTag>()
        try {
            val now = LocalDateTime.now()
            for (i in 0 until printCount) {
                val tagNo = tagNos[i]
                val prodTag = prodTagMapStruct.toEntity(dto).apply {
                    id = IdUtil.generateId()
                    userId = userInfo.userId
                    username = userInfo.username
                    realName = userInfo.realName
                    this.tagNo = tagNo
                    createTime = now
                    deleted = 0
                }

                prodTagPlusService.save(prodTag)

                val printLog = PrintLog().apply {
                    id = IdUtil.generateId()
                    no = tagNo
                    type = 1
                    tempId = effectiveTempId
                    userId = userInfo.userId
                    username = userInfo.username
                    realName = userInfo.realName
                }
                printLogMapper.insert(printLog)

                prodTagList.add(prodTag)
            }

            pmt.commit(status)
            log.info("批量生成纸箱标签成功: prodNo={}, count={}, qty={}, userId={}", prodOrder.prodNo, printCount, dto.qty, userInfo.userId)
        } catch (e: Exception) {
            pmt.rollback(status)
            log.error("批量生成纸箱标签失败: prodNo={}, count={}", prodOrder.prodNo, printCount, e)
            if (e is org.springframework.dao.DuplicateKeyException) {
                throw WebException("生成标签失败：标签号存在冲突，请重试", e)
            }
            throw if (e is WebException) e else WebException("生成纸箱标签失败: ${e.message}", e)
        }

        if (effectiveTempId != null) {
            return if (printCount == 1) {
                generateExcel(prodTagList[0], prodOrder, effectiveTempId)
            } else {
                generateBatchExcel(prodTagList, prodOrder, effectiveTempId)
            }
        }

        return null
    }

    /**
     * 批量生成标签多页 PDF。
     */
    private fun generateBatchExcel(prodTags: List<ProdTag>, prodOrder: ProdOrder, tempId: String): ByteArray {
        val fileTemp = fileTempPlusService.byId(tempId)

        if (fileTemp?.path.isNullTransOrBlank()) {
            throw WebException("打印模板文件未上传")
        }

        val templatePath = "${staticYmlConfig.fullTemplate()}${File.separator}${fileTemp.path}"
        val dataList = prodTags.map { prepareReportData(it, prodOrder) }

        return ProdTagReport().generateBatch(templatePath, dataList)
    }

    /**
     * 生成标签 PDF。
     * 流程：获取 tempId → 查询模板 path → 拼接完整路径 → 生成 PDF
     */
    private fun generateExcel(prodTag: ProdTag, prodOrder: ProdOrder, tempId: String): ByteArray {
        val fileTemp = fileTempPlusService.byId(tempId)

        if (fileTemp?.path.isNullTransOrBlank()) {
            throw WebException("打印模板文件未上传")
        }

        val templatePath = "${staticYmlConfig.fullTemplate()}${File.separator}${fileTemp.path}"
        System.err.println("templatePath@@$templatePath")
        val data = prepareReportData(prodTag, prodOrder)

        return ProdTagReport().generate(templatePath, data)
    }

    private fun CharSequence?.isNullTransOrBlank(): Boolean = this == null || this.isBlank()

    /**
     * 准备报表数据 Map。
     */
    private fun prepareReportData(prodTag: ProdTag, prodOrder: ProdOrder): Map<String, Any> {
        val data = HashMap<String, Any>()
        data["客户编号"] = prodOrder.customerCode ?: ""
        data["工单号"] = prodOrder.erpOrderNo ?: ""
        data["客户订单号"] = prodOrder.customerOrderNo ?: ""
        data["产品类别"] = prodOrder.productCategory ?: ""
        data["规格型号"] = prodOrder.spec ?: ""
        data["数量"] = prodTag.qty.toString()
        data["毛重"] = prodTag.grossWeight.toString()
        data["净重"] = prodTag.netWeight.toString()
        data["存货编码"] = prodOrder.inventoryCode ?: ""
        data["日期"] = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))
        data["生产单号"] = prodTag.tagNo ?: ""
        data["料号"] = prodOrder.custMaterialNo ?: "P7"
        return data
    }

    /**
     * 按生产单号查询标签视图列表。
     */
    fun listByProdNo(search: ProdTagSearch): List<VProdTag> {
        val list = prodTagPlusService.listVo(search)
        val orderIds = list.mapNotNull { it.prodOrderId }.distinct()
        if (orderIds.isNotEmpty()) {
            val orderTempMap = productionOrderPlusService.listByIds(orderIds)
                .associate { it.id to it.tempId }
            list.forEach { it.tempId = orderTempMap[it.prodOrderId] }
        }
        return list
    }

    /**
     * 分页查询标签视图。
     */
    fun page(search: ProdTagSearch, current: Long, size: Long): Map<String, Any> {
        val pageObj = prodTagPlusService.page(search, current, size)
        val result = HashMap<String, Any>()
        result["total"] = pageObj.total
        result["records"] = pageObj.records
        return result
    }

    /**
     * 按标签号查询标签详情，并根据标志位执行占用校验。
     */
    fun findVoByTagNo(tagNo: String, flag: Int): VProdTag {
        when (flag) {
            1 -> palletTagPlusService.assertNotExists(tagNo, "【${tagNo}】纸箱标签已打包")
            2 -> stockInventoryPlusService.assertNotExists(tagNo, "【${tagNo}】纸箱标签已入库")
            7 -> stockInventoryPlusService.assertNotExists(tagNo)
        }

        val result = if (flag == 3) {
            stockInTagPlusService.findVoByTagNo(tagNo)
        } else {
            prodTagPlusService.findVoByTagNo(tagNo)
        }
        return result ?: throw WebException("【${tagNo}】纸箱标签不存在")
    }

    /**
     * 检查条码对应的存货编码是否在发货指令单明细中，并校验数量不超过计划发货数量
     *
     * @param shipNo 发货指令单号
     * @param tagNo  纸箱条码
     * @return 标签视图对象
     */
    fun checkShipTag(shipNo: String, tagNo: String): VProdTag {
        val shipOrder = shipOrderPlusService.findByNo(shipNo)
            ?: throw WebException("发货指令单【${shipNo}】不存在")

        val tag = prodTagPlusService.findVoByTagNo(tagNo)
            ?: throw WebException("条码【${tagNo}】不存在")

        val details = shipOrderDetailPlusService.listByPId(shipOrder.id)
        val matchedDetails = details.filter { d -> d.inventoryCode != null && d.inventoryCode == tag.inventoryCode }

        if (matchedDetails.isEmpty()) {
            throw WebException("【${tagNo}】存货编码【${tag.inventoryCode}】不在发货指令清单中")
        }

        // 1. 检查当前条码是否已在此发货指令单的历史记录中
        val historyRecords = shipRecordPlusService.listByShipOrder(shipOrder.shipNo)
        val historyTagNos = historyRecords.mapNotNull { it.tagNo }.filter { it.isNotBlank() }.toSet()
        if (historyTagNos.contains(tagNo)) {
            throw WebException("条码【${tagNo}】已在此发货单中发货，请勿重复扫描")
        }

        // 2. 计算该存货编码的历史已发总数量
        val historyProdTags = if (historyTagNos.isNotEmpty()) {
            prodTagPlusService.listByTagNos(historyTagNos.toList())
        } else {
            emptyList()
        }
        val historyQty = historyProdTags
            .filter { it.inventoryCode == tag.inventoryCode }
            .fold(BigDecimal.ZERO) { acc, t -> acc.add(t.qty ?: BigDecimal.ZERO) }

        // 3. 计算该存货编码在发货指令单中的计划发货总数量
        val planQty = matchedDetails.fold(BigDecimal.ZERO) { acc, d ->
            acc.add(d.qty ?: BigDecimal.ZERO)
        }

        // 4. 当前条码数量与超量校验
        val curQty = tag.qty ?: BigDecimal.ZERO
        val totalQty = historyQty.add(curQty)
        if (totalQty > planQty) {
            val remainQty = planQty.subtract(historyQty).max(BigDecimal.ZERO)
            throw WebException("存货编码【${tag.inventoryCode}】计划发货数量为 $planQty，已发数量为 $historyQty，当前条码数量为 $curQty，剩余最多可发 $remainQty，超出计划发货数量")
        }

        return tag
    }

    /**
     * 检查条码对应的存货编码是否在调拨指令单明细中，并校验数量不超过计划调拨数量
     *
     * @param orderNo 调拨指令单号
     * @param tagNo   纸箱条码
     * @return 标签视图对象
     */
    fun checkTransferTag(orderNo: String, tagNo: String): VProdTag {
        val transferOrder = transferOrderPlusService.findByNo(orderNo)
            ?: throw WebException("调拨指令单【${orderNo}】不存在")

        val tag = prodTagPlusService.findVoByTagNo(tagNo)
            ?: throw WebException("条码【${tagNo}】不存在")

        val details = transferOrderDetailPlusService.listById(transferOrder.id)
        val matchedDetails = details.filter { d -> d.inventoryCode != null && d.inventoryCode == tag.inventoryCode }

        if (matchedDetails.isEmpty()) {
            throw WebException("【${tagNo}】存货编码【${tag.inventoryCode}】不在调拨指令清单中")
        }

        // 1. 检查当前条码是否已在此调拨指令单的历史记录中
        val historyRecords = transferRecordPlusService.listByTransferOrderNo(transferOrder.orderNo)
        val historyTagNos = historyRecords.mapNotNull { it.tagNo }.filter { it.isNotBlank() }.toSet()
        if (historyTagNos.contains(tagNo)) {
            throw WebException("条码【${tagNo}】已在此调拨单中调拨，请勿重复扫描")
        }

        // 2. 计算该存货编码的历史已调拨总数量
        val historyProdTags = if (historyTagNos.isNotEmpty()) {
            prodTagPlusService.listByTagNos(historyTagNos.toList())
        } else {
            emptyList()
        }
        val historyQty = historyProdTags
            .filter { it.inventoryCode == tag.inventoryCode }
            .fold(BigDecimal.ZERO) { acc, t -> acc.add(t.qty ?: BigDecimal.ZERO) }

        // 3. 计算该存货编码在调拨指令单中的计划调拨总数量
        val planQty = matchedDetails.fold(BigDecimal.ZERO) { acc, d ->
            acc.add(d.qty ?: BigDecimal.ZERO)
        }

        // 4. 当前条码数量与超量校验
        val curQty = tag.qty ?: BigDecimal.ZERO
        val totalQty = historyQty.add(curQty)
        if (totalQty > planQty) {
            val remainQty = planQty.subtract(historyQty).max(BigDecimal.ZERO)
            throw WebException("存货编码【${tag.inventoryCode}】计划调拨数量为 $planQty，已调拨数量为 $historyQty，当前条码数量为 $curQty，剩余最多可调 $remainQty，超出计划调拨数量")
        }

        return tag
    }

    /**
     * 检查条码对应的存货编码是否在备料指令单明细中，并校验数量不超过计划数量
     *
     * @param prepNo 备料指令单号
     * @param tagNo  纸箱条码
     * @return 标签视图对象
     */
    fun checkPrepTag(prepNo: String, tagNo: String): VProdTag {
        val prepOrder = prepOrderPlusService.findByNo(prepNo)

        val tag = prodTagPlusService.findVoByTagNo(tagNo)
            ?: throw WebException("条码【${tagNo}】不存在")

        val details = prepOrderDetailPlusService.listByPId(prepOrder.id)
        val matchedDetails = details.filter { d -> d.inventoryCode != null && d.inventoryCode == tag.inventoryCode }

        if (matchedDetails.isEmpty()) {
            throw WebException("【${tagNo}】存货编码【${tag.inventoryCode}】不在备料指令清单中")
        }

        // 1. 检查当前条码是否已在此备料指令单的历史记录中
        val historyRecords = prepRecordPlusService.listByPrepOrderNo(prepOrder.prepNo)
        val historyTagNos = historyRecords.mapNotNull { it.tagNo }.filter { it.isNotBlank() }.toSet()
        if (historyTagNos.contains(tagNo)) {
            throw WebException("条码【${tagNo}】已在此备料单中备料，请勿重复扫描")
        }

        // 2. 计算该存货编码的历史已备总数量
        val historyProdTags = if (historyTagNos.isNotEmpty()) {
            prodTagPlusService.listByTagNos(historyTagNos.toList())
        } else {
            emptyList()
        }
        val historyQty = historyProdTags
            .filter { it.inventoryCode == tag.inventoryCode }
            .fold(BigDecimal.ZERO) { acc, t -> acc.add(t.qty ?: BigDecimal.ZERO) }

        // 3. 计算该存货编码在指令单中的计划总数量
        val planQty = matchedDetails.fold(BigDecimal.ZERO) { acc, d ->
            val itemQty = d.totalQty?.takeIf { it > BigDecimal.ZERO } ?: d.qty ?: BigDecimal.ZERO
            acc.add(itemQty)
        }

        // 4. 当前条码数量与超量校验
        val curQty = tag.qty ?: BigDecimal.ZERO
        val totalQty = historyQty.add(curQty)
        if (totalQty > planQty) {
            val remainQty = planQty.subtract(historyQty).max(BigDecimal.ZERO)
            throw WebException("存货编码【${tag.inventoryCode}】计划数量为 $planQty，已备数量为 $historyQty，当前条码数量为 $curQty，剩余最多可备 $remainQty，超出计划数量")
        }

        return tag
    }

    /**
     * 补打标签，生成并返回标签 PDF。
     * @param tagId 标签主键 ID
     * @return PDF 字节数组
     */
    fun reprint(tagId: String, tempId: String? = null): ByteArray? {
        val vProdTag = prodTagPlusService.findById(tagId)
            ?: throw WebException("标签不存在")
        if (vProdTag.deleted != null && vProdTag.deleted != 0) {
            throw WebException("标签已作废，无法补打")
        }

        val prodOrder = productionOrderPlusService.findById(vProdTag.prodOrderId)
            ?: throw WebException("关联的生产单不存在")
        val effectiveTempId = tempId?.takeIf { it.isNotBlank() } ?: prodOrder.tempId
        if (effectiveTempId == null) {
            throw WebException("该生产单未绑定打印模板且未指定模板")
        }

        val prodTag = prodTagPlusService.getById(tagId)
        val userInfo = UserContext.require()

        // 记录补打日志（type=1 纸箱标签）
        val printLog = PrintLog().apply {
            id = IdUtil.generateId()
            no = vProdTag.tagNo
            type = 1
            this.tempId = effectiveTempId
            userId = userInfo.userId
            username = userInfo.username
            realName = userInfo.realName
        }
        printLogMapper.insert(printLog)

        log.info("补打纸箱标签: tagNo={}, prodNo={}, tempId={}, userId={}", vProdTag.tagNo, prodOrder.prodNo, effectiveTempId, userInfo.userId)

        return try {
            generateExcel(prodTag, prodOrder, effectiveTempId)
        } catch (e: Exception) {
            throw WebException(e.message)
        }
    }

    fun softDelById(id: String) {
        val tag = prodTagPlusService.findById(id)

        // TAG-7：删除前检查是否已打托或已入库，被引用时拒绝删除
        if (palletTagPlusService.findByTagNo(tag.tagNo) != null) {
            throw WebException("【${tag.tagNo}】已打托，不能删除")
        }
        if (stockInTagPlusService.findByTagNo(tag.tagNo) != null) {
            throw WebException("【${tag.tagNo}】已入库，不能删除")
        }

        super.changeDel(
            prodTagPlusService.baseMapper,
            ProdTag::getDeleted,
            1
        ) {
            eq(ProdTag::getId, id)
        }
        log.info("删除/作废纸箱标签: id={}, tagNo={}", id, tag.tagNo)
    }

    fun listByPrep(prepId : String) : List<VStockTag>{
        return prodTagPlusService.baseMapper.listByPrep(prepId)
    }

}
