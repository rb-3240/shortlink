package com.rb3240.shortlink.mapper;

import com.rb3240.shortlink.model.Link;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * link 表的数据访问接口，SQL 写在 resources/mapper/LinkMapper.xml 里。
 */
@Mapper
public interface LinkMapper {

    /**
     * 插入一条短链记录，成功后 link.id 会被自动填上数据库生成的自增 ID。
     * 如果 short_code 和已有记录重复，会抛出 DuplicateKeyException。
     */
    int insert(Link link);

    /**
     * 按短码查记录，查不到返回 null。
     */
    Link findByShortCode(@Param("shortCode") String shortCode);
    int incrementClickCount(@Param("id") Long id);
    int insertClick(@Param("linkId") Long linkId);
}
