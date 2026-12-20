package com.mooc.learning.mapper;

import com.mooc.learning.domain.po.PointsBoard;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Param;

/**
 * <p>
 * 学霸天梯榜 Mapper 接口
 * </p>
 *
 * @author author
 * @since 2026-07-29
 */
public interface PointsBoardMapper extends BaseMapper<PointsBoard> {

    @org.apache.ibatis.annotations.Select("SELECT COUNT(*) FROM information_schema.tables " +
            "WHERE table_schema = DATABASE() AND table_name = #{name}")
    int countBoardTable(@Param("name") String name);

    void createPointsBoardTable(@Param("tableName") String tableName);
}
