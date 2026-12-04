package com.axlero.dashboard.Criteria_API.trash.dto;

/**
 * Contract: openapi TrashItem (id, type, name, deletedAt, purgeAt). dashboardId is an addition: a widget's restore URL
 * contains its dashboard id and the contract's TrashItem has no way to say which one. It is null for dashboards.
 */
public record TrashItem(String id, String type, String name, String dashboardId, String deletedAt, String purgeAt) {
}
