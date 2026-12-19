package com.roomscanner.cp.review.api;

@com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.ALWAYS)
public record SubcategoriesDto(SubcategoryStatsDto service, SubcategoryStatsDto friendliness, SubcategoryStatsDto room) {}
