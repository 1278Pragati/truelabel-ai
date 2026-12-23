package com.truelabelai.truelabel_ai.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Ingredient implements Serializable {
    private String name;
    private String quantity;
    private Double percentage;
    private Integer orderIndex;
}