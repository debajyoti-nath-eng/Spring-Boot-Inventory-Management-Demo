Feature: Inventory API
  The inventory API exposes the seeded product catalog.

  Scenario: Read the first page of products
    Given the inventory API is running
    When I request the first page of products
    Then the response contains one product
