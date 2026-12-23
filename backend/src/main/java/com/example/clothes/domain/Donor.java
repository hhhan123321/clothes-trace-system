package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("donor")
public class Donor {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String donorName;
    private String phone;
    private Integer donorType;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
