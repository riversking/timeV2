package com.rivers.ai.dto;

import java.util.List;

public record SkillVO(String key, String name, String category, String description,
                      List<String> examples, boolean enabled) {
}