package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("collection_point")
public class CollectionPoint {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String pointCode;
    private String pointName;
    private String address;
    private String contactPerson;
    private String contactPhone;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
