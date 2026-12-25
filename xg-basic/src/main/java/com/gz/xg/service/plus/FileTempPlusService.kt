package com.gz.xg.service.plus

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper
import com.baomidou.mybatisplus.extension.plugins.pagination.Page
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl
import com.github.yulichang.wrapper.MPJLambdaWrapper
import com.gz.xg.domain.entity.FileTemp
import com.gz.xg.domain.search.FileTempSearch
import com.gz.xg.exception.WebException
import com.gz.xg.mapper.FileTempMapper
import org.springframework.stereotype.Service

@Service
class FileTempPlusService : ServiceImpl<FileTempMapper, FileTemp>() {

    fun existsByNameAndType(name: String, type: Int): FileTemp? {
        return getOne(
            LambdaQueryWrapper<FileTemp>()
                .eq(FileTemp::getName, name)
                .eq(FileTemp::getType, type)
                .eq(FileTemp::getDeleted, 0)
        )
    }

    fun byId(id: String): FileTemp {
        return getById(id) ?: throw WebException("模板不存在")
    }

    /**
     * 分页查询文件模板。
     */
    fun pageBySearch(page: Page<FileTemp>, search: FileTempSearch): Page<FileTemp> {
        val wrapper = MPJLambdaWrapper<FileTemp>()
            .like(!search.name.isNullOrBlank(), FileTemp::getName, search.name)
            .eq(search.type != null, FileTemp::getType, search.type)
            .eq(FileTemp::getDeleted, 0)
            .orderByDesc(FileTemp::getId)
        return page(page, wrapper)
    }

    /**
     * 查询可选模板列表（用于下拉框）。
     */
    fun listForSelect(type: Int? = null): List<FileTemp> {
        val wrapper = MPJLambdaWrapper<FileTemp>()
            .select(
                FileTemp::getId,
                FileTemp::getName,
                FileTemp::getType,
                FileTemp::getWidth,
                FileTemp::getHeight,
                FileTemp::getIsDefault
            )
            .eq(type != null, FileTemp::getType, type)
            .eq(FileTemp::getDeleted, 0)
            .orderByDesc(FileTemp::getIsDefault)
            .orderByDesc(FileTemp::getId)
        return list(wrapper)
    }

    fun byDefault(type : Int) : String{
        val defaultWrapper = MPJLambdaWrapper<FileTemp>()
            .eq(FileTemp::getType, type)
            .eq(FileTemp::getIsDefault, true)
            .select("top 1 *")

        val fileTemp = super.getOne(defaultWrapper)
            ?: super.getOne(
                MPJLambdaWrapper<FileTemp>()
                    .eq(FileTemp::getType, type)
                    .select("top 1 *")
            )
        return fileTemp.id

    }

    /**
     * 优先按传入 tempId 查询未删除模板，未传时按 type 查询默认模板（或任意未删除模板）。
     */
    fun findByIdOrDefault(tempId: String?, type: Int): FileTemp? {
        val cleanTempId = tempId?.trim()
        if (!cleanTempId.isNullOrBlank()) {
            return getOne(
                LambdaQueryWrapper<FileTemp>()
                    .eq(FileTemp::getId, cleanTempId)
                    .eq(FileTemp::getDeleted, 0)
            ) ?: throw WebException("模板不存在")
        }

        val defaultTemp = getOne(
            LambdaQueryWrapper<FileTemp>()
                .eq(FileTemp::getType, type)
                .eq(FileTemp::getIsDefault, true)
                .eq(FileTemp::getDeleted, 0)
                .orderByDesc(FileTemp::getId)
                .last("OFFSET 0 ROWS FETCH NEXT 1 ROWS ONLY")
        )
        if (defaultTemp != null) {
            return defaultTemp
        }

        return getOne(
            LambdaQueryWrapper<FileTemp>()
                .eq(FileTemp::getType, type)
                .eq(FileTemp::getDeleted, 0)
                .orderByDesc(FileTemp::getId)
                .last("OFFSET 0 ROWS FETCH NEXT 1 ROWS ONLY")
        )
    }

}
