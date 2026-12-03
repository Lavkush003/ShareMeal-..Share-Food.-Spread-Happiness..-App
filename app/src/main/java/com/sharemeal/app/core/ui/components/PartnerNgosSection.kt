package com.sharemeal.app.core.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sharemeal.app.R
import com.sharemeal.app.core.ui.Spacing

data class PartnerNgo(
    val name: String,
    val category: NgoRegion,
    val locationName: String,
    val address: String,
    val contactPerson: String,
    val phone: String,
    val capacity: String,
    val verified: Boolean = true,
    val highlights: String
)

enum class NgoRegion(val label: String) {
    ALL("All Partner NGOs"),
    JALANDHAR_LPU("Jalandhar & LPU"),
    KAPURTHALA("Kapurthala"),
    NATIONAL("National Leaders")
}

val samplePartnerNgos = listOf(
    PartnerNgo(
        name = "Sparsh Social Welfare Society",
        category = NgoRegion.JALANDHAR_LPU,
        locationName = "LPU Campus / Phagwara",
        address = "Law Gate Road, Near LPU Main Gate, Phagwara",
        contactPerson = "Dr. Gurpreet Singh",
        phone = "+91 98150 99882",
        capacity = "500+ meals/day",
        highlights = "Student & community food drives around LPU Law Gate & GT Road eateries"
    ),
    PartnerNgo(
        name = "Aashray Welfare Foundation",
        category = NgoRegion.JALANDHAR_LPU,
        locationName = "Model Town, Jalandhar",
        address = "142-A, Model Town Market, Jalandhar, Punjab 144003",
        contactPerson = "Ramanpreet Kaur",
        phone = "+91 98721 44512",
        capacity = "350+ meals/day",
        highlights = "Direct surplus distribution to hospital attendants & night shelters"
    ),
    PartnerNgo(
        name = "Seva Welfare Trust",
        category = NgoRegion.KAPURTHALA,
        locationName = "Kapurthala City",
        address = "Sultanpur Lodhi Road, Near Shalimar Garden, Kapurthala",
        contactPerson = "Sardar Harjit Singh",
        phone = "+91 94172 33410",
        capacity = "300+ meals/day",
        highlights = "Fresh meal recovery & daily langar distribution across Kapurthala"
    ),
    PartnerNgo(
        name = "Jan Seva Samiti",
        category = NgoRegion.JALANDHAR_LPU,
        locationName = "Jyoti Chowk, Jalandhar",
        address = "Near Jyoti Chowk, Central Jalandhar 144001",
        contactPerson = "Amit Verma",
        phone = "+91 98144 11223",
        capacity = "400+ meals/day",
        highlights = "Night food drives & emergency community kitchens"
    ),
    PartnerNgo(
        name = "Robin Hood Army (Punjab Chapter)",
        category = NgoRegion.NATIONAL,
        locationName = "Pan India & Punjab",
        address = "Jalandhar & Phagwara Volunteer Hubs",
        contactPerson = "Robin Hood Volunteers",
        phone = "+91 85271 23456",
        capacity = "10,000+ meals/day",
        highlights = "Zero-cost volunteer network recovering surplus food from weddings & events"
    ),
    PartnerNgo(
        name = "Akshaya Patra Foundation",
        category = NgoRegion.NATIONAL,
        locationName = "Pan India",
        address = "National Food Relief Drive",
        contactPerson = "Toll Free Helpline",
        phone = "1800 425 4500",
        capacity = "2,000,000+ meals/day",
        highlights = "World's largest mid-day meal program & nationwide hunger relief"
    ),
    PartnerNgo(
        name = "Feeding India (by Zomato)",
        category = NgoRegion.NATIONAL,
        locationName = "Pan India (150+ Cities)",
        address = "Food Recovery Hub",
        contactPerson = "Support Coordinator",
        phone = "+91 98711 54321",
        capacity = "50,000+ meals/day",
        highlights = "Tech-enabled surplus food logistics connecting restaurants to local shelters"
    ),
    PartnerNgo(
        name = "No Food Waste India",
        category = NgoRegion.NATIONAL,
        locationName = "Pan India",
        address = "Surplus Recovery Center",
        contactPerson = "Helpline",
        phone = "+91 90877 90877",
        capacity = "15,000+ meals/day",
        highlights = "Target 2 UN Sustainable Goal – Zero Hunger Food Drive"
    )
)

/**
 * Compact preview card placed at the bottom of Home / Dashboard screens
 */
@Composable
fun ExplorePartnerNgosCard(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(Spacing.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.VolunteerActivism,
                            contentDescription = null,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(Spacing.md))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Verified Partner NGOs",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Jalandhar • LPU / Phagwara • Kapurthala • Pan India",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(Spacing.md))

            Button(
                onClick = onClick,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Text(
                    text = "View All Partner NGOs & Contacts",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.width(Spacing.xs))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Dedicated Full Screen displaying All Partner NGOs with Region Filters & Contacts
 */
@Composable
fun PartnerNgosScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            ShareMealTopAppBar(
                title = "Verified Partner NGOs",
                onBack = onBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(
                start = Spacing.lg,
                end = Spacing.lg,
                top = Spacing.md,
                bottom = 88.dp
            ),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            item {
                PartnerNgosSection()
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PartnerNgosSection(
    modifier: Modifier = Modifier
) {
    var selectedRegion by remember { mutableStateOf(NgoRegion.ALL) }
    val uriHandler = LocalUriHandler.current

    val filteredNgos = remember(selectedRegion) {
        if (selectedRegion == NgoRegion.ALL) {
            samplePartnerNgos
        } else {
            samplePartnerNgos.filter { it.category == selectedRegion }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        // Impact Header Banner
        ImpactHeaderBanner()

        // Section Title
        SectionHeader(title = "All Partner Organizations")

        // Region Filter Chips
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            NgoRegion.entries.forEach { region ->
                val isSelected = selectedRegion == region
                AssistChip(
                    onClick = { selectedRegion = region },
                    label = { Text(region.label) },
                    colors = AssistChipDefaults.assistChipColors(
                        containerColor = if (isSelected) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        labelColor = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    ),
                    shape = RoundedCornerShape(20.dp)
                )
            }
        }

        // NGO Cards
        filteredNgos.forEach { ngo ->
            PartnerNgoCard(
                ngo = ngo,
                onCall = {
                    val cleanPhone = ngo.phone.replace(" ", "").replace("-", "")
                    runCatching { uriHandler.openUri("tel:$cleanPhone") }
                }
            )
        }
    }
}

@Composable
private fun ImpactHeaderBanner() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFF065F46)
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFF065F46),
                            Color(0xFF044E39)
                        )
                    )
                )
                .padding(Spacing.lg)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFFD1FAE5),
                        contentColor = Color(0xFF065F46),
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.VolunteerActivism,
                                contentDescription = null,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(Spacing.md))
                    Column {
                        Text(
                            text = "Surplus Food Rescue Network",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Text(
                            text = "Jalandhar • LPU / Phagwara • Kapurthala • Pan India",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD1FAE5)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(Spacing.md))

                // Stats Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ImpactStat(value = "1,25,000+", label = "Meals Saved")
                    ImpactStat(value = "25+", label = "Partner NGOs")
                    ImpactStat(value = "100%", label = "Zero Waste")
                }
            }
        }
    }
}

@Composable
private fun ImpactStat(value: String, label: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.ExtraBold,
            color = Color(0xFFD1FAE5)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.9f)
        )
    }
}

@Composable
private fun PartnerNgoCard(
    ngo: PartnerNgo,
    onCall: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(modifier = Modifier.padding(Spacing.md)) {
            // Top Row: Title + Verification Badge + Region Tag
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Verified,
                    contentDescription = "Verified NGO",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(Spacing.xs))
                Text(
                    text = ngo.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
                StatusChip(
                    label = ngo.locationName.take(20),
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }

            Spacer(modifier = Modifier.height(Spacing.xs))

            // Capacity & Highlights
            Text(
                text = ngo.highlights,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(Spacing.sm))

            // Address Row
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = ngo.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }

            Spacer(modifier = Modifier.height(Spacing.xs))

            // Contact & Call Action Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "${ngo.contactPerson} (${ngo.capacity})",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontWeight = FontWeight.Medium
                    )
                }

                OutlinedButton(
                    onClick = onCall,
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(
                        horizontal = 12.dp,
                        vertical = 4.dp
                    )
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Call,
                        contentDescription = "Call NGO",
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = "Call",
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
    }
}
