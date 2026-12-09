package com.example.inventory.controller;

/**
 * URL constants shared by controllers, tests and the RAML ({@code baseUri: .../api/{version}}).
 */
public final class ApiPaths {

    /** Version prefix of every endpoint. */
    public static final String V1 = "/api/v1";
    /** Products collection. */
    public static final String PRODUCTS = V1 + "/products";
    /** Categories collection. */
    public static final String CATEGORIES = V1 + "/categories";
    /** Suppliers collection. */
    public static final String SUPPLIERS = V1 + "/suppliers";
    /** Warehouses collection. */
    public static final String WAREHOUSES = V1 + "/warehouses";
    /** Stock business actions. */
    public static final String INVENTORY = V1 + "/inventory";
    /** Stock items collection. */
    public static final String STOCK_ITEMS = V1 + "/stock-items";
    /** Stock journal collection. */
    public static final String STOCK_MOVEMENTS = V1 + "/stock-movements";
    /** Reports. */
    public static final String REPORTS = V1 + "/reports";
    /** Optional operator-name header recorded on stock movements (informational, not authenticated). */
    public static final String OPERATOR_HEADER = "X-Operator";

    private ApiPaths() {
    }
}
