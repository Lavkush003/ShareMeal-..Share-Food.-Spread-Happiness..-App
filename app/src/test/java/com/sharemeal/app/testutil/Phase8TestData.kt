package com.sharemeal.app.testutil

import com.sharemeal.app.domain.model.FoodCategory
import com.sharemeal.app.domain.model.FoodClassification
import com.sharemeal.app.domain.model.FoodDiscoveryItem
import com.sharemeal.app.domain.model.FoodDonation
import com.sharemeal.app.domain.model.DonationQuantityUnit
import com.sharemeal.app.domain.model.GeoPoint

fun testDonation(
    id: String = "donation-1",
    donorId: String = "donor-1",
    city: String = "Bengaluru",
    pinCode: String = "560001",
    location: GeoPoint? = null,
    deadline: Long = 1_000_000L,
    quantity: Int = 10
): FoodDonation = FoodDonation(
    id = id,
    donorId = donorId,
    title = "Surplus food $id",
    description = "Fresh surplus food",
    category = FoodCategory.COOKED_MEAL,
    images = emptyList(),
    quantity = quantity,
    quantityUnit = DonationQuantityUnit.MEALS,
    customQuantityUnit = null,
    classification = FoodClassification.VEGETARIAN,
    preparedAt = 0L,
    pickupWindowStart = 0L,
    pickupDeadline = deadline,
    storageConditions = "Ambient",
    packaging = "Sealed container",
    allergenInformation = "None declared",
    foodConditionDeclared = true,
    pickupAddress = "12 Test Road",
    city = city,
    state = "Karnataka",
    pinCode = pinCode,
    contactPerson = "Test Donor",
    contactPhone = "9000000000",
    specialInstructions = null,
    location = location,
    createdAt = 0L
)

fun testDiscoveryItem(
    id: String,
    distanceKm: Double? = null,
    location: GeoPoint? = null,
    city: String = "Bengaluru",
    pinCode: String = "560001",
    deadline: Long = 1_000_000L,
    quantity: Int = 10
): FoodDiscoveryItem = FoodDiscoveryItem(
    donation = testDonation(
        id = id,
        city = city,
        pinCode = pinCode,
        location = location,
        deadline = deadline,
        quantity = quantity
    ),
    donorName = "Donor $id",
    distanceKm = distanceKm,
    mapLocation = location,
    availableQuantity = quantity
)
