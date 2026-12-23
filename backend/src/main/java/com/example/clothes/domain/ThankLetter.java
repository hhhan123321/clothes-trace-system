package com.example.clothes.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import java.time.LocalDateTime;

@Data
@TableName("thank_letter")
public class ThankLetter {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String letterNo;
    private Long batchId;
    private Long donorId;
    private String donorNameSnapshot;
    private LocalDateTime issuedAt;
    private String content;
    private Integer status;
}
