package com.gz.xg.u8.mapper

import org.apache.ibatis.annotations.Mapper
import org.apache.ibatis.annotations.Param
import org.apache.ibatis.annotations.Select

/**
 * U8 链接服务器原生 SQL / 存储过程 Mapper。
 */
@Mapper
interface U8SqlMapper {

    /**
     * 调用 U8 存储过程 GetBatchProperty 查询指定存货与批次的原货位。
     */
    @Select("EXEC [U8].[U8API].dbo.GetBatchProperty @cinvcode = #{cinvcode}, @cbatch = #{cbatch}")
    //@Select("SELECT '' ")
    fun getBatchProperty(
        @Param("cinvcode") cinvcode: String,
        @Param("cbatch") cbatch: String
    ): List<String?>
}
