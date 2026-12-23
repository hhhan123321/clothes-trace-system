package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import lombok.Data;

@Data
@TableName("item_tag")
public class ItemTag {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String tagCode;
    private String tagName;
    private String tagType;
    private Integer sortOrder;
    private Integer status;
}
