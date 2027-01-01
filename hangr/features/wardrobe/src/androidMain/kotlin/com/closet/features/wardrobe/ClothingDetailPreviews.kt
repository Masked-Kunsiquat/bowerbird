package com.closet.features.wardrobe

import android.content.res.Configuration
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.closet.core.data.model.BrandEntity
import com.closet.core.data.model.CategoryEntity
import com.closet.core.data.model.ClothingItemDetail
import com.closet.core.data.model.ClothingItemEntity
import com.closet.core.data.model.ClothingStatus
import com.closet.core.data.model.ColorEntity
import com.closet.core.data.model.MaterialEntity
import com.closet.core.data.model.OccasionEntity
import com.closet.core.data.model.SeasonEntity
import com.closet.core.data.model.SubcategoryEntity
import com.closet.core.data.model.WashStatus
import com.closet.core.ui.theme.ClosetTheme

// ─── Shared preview data ──────────────────────────────────────────────────────

internal val previewDetailItem = ClothingItemDetail(
    item = ClothingItemEntity(
        id = 1L,
        name = "Vintage Denim Jacket",
        purchasePrice = 85.00,
        status = ClothingStatus.Active,
        washStatus = WashStatus.Clean,
        isFavorite = 1,
        notes = "Great for layering. Found at a thrift store in Brooklyn.",
    ),
    wearCount = 12,
    category = CategoryEntity(id = 1L, name = "Tops", sortOrder = 1),
    subcategory = SubcategoryEntity(id = 2L, categoryId = 1L, name = "Jackets", sortOrder = 2),
    brand = BrandEntity(id = 1L, name = "Levi's", normalizedName = "levi's"),
    sizeValue = null,
    colors = listOf(
        ColorEntity(id = 1L, name = "Blue", hex = "#3A6BAE"),
        ColorEntity(id = 2L, name = "White", hex = "#FFFFFF"),
    ),
    materials = listOf(
        MaterialEntity(id = 1L, name = "Denim"),
        MaterialEntity(id = 2L, name = "Cotton"),
    ),
    seasons = listOf(
        SeasonEntity(id = 1L, name = "Spring", icon = "flower"),
        SeasonEntity(id = 3L, name = "Fall", icon = "leaf"),
    ),
    occasions = listOf(
        OccasionEntity(id = 1L, name = "Casual", icon = "couch"),
        OccasionEntity(id = 2L, name = "Weekend", icon = "coffee"),
    ),
    patterns = emptyList(),
)

internal val previewDetailItemMinimal = ClothingItemDetail(
    item = ClothingItemEntity(
        id = 2L,
        name = "Plain White Tee",
        status = ClothingStatus.Active,
        washStatus = WashStatus.Dirty,
        isFavorite = 0,
    ),
    wearCount = 0,
    category = CategoryEntity(id = 1L, name = "Tops", sortOrder = 1),
    subcategory = null,
    brand = null,
    sizeValue = null,
    colors = emptyList(),
    materials = emptyList(),
    seasons = emptyList(),
    occasions = emptyList(),
    patterns = emptyList(),
)

// ─── The page ─────────────────────────────────────────────────────────────────

@Preview(showBackground = true, heightDp = 1400, name = "Piece - Light")
@Preview(showBackground = true, heightDp = 1400, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Piece - Dark")
@Preview(showBackground = true, heightDp = 1800, widthDp = 360, fontScale = 1.5f, name = "Piece - Large text")
@Composable
private fun ClothingDetailPreview() {
    DetailPreview(previewDetailItem)
}

@Preview(showBackground = true, heightDp = 1200, name = "Piece - Nothing filled in")
@Composable
private fun ClothingDetailMinimalPreview() {
    DetailPreview(previewDetailItemMinimal)
}

@Composable
private fun DetailPreview(detail: ClothingItemDetail) {
    ClosetTheme {
        Surface {
            ClothingDetailContent(
                detail = detail,
                sizeSystems = emptyList(),
                wearHistory = emptyList(),
                image = null,
                isRedetecting = false,
                onToggleWash = {},
                onLogWear = {},
                onPickStatus = {},
                onPick = {},
                onEdit = {},
                onOpenDay = {},
                onShowAllWears = {},
            )
        }
    }
}

// ─── Re-detect colors ─────────────────────────────────────────────────────────

@Preview(showBackground = true, name = "Re-detect sheet - Light")
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Re-detect sheet - Dark")
@Composable
private fun RedetectColorsContentPreview() {
    ClosetTheme {
        Surface {
            RedetectColorsContent(
                current = previewDetailItem.colors,
                proposed = listOf(
                    ColorEntity(id = 5L, name = "Navy", hex = "#27345A") to 0.71,
                    ColorEntity(id = 2L, name = "White", hex = "#F2F0EA") to 0.29,
                ),
                onApply = {},
                onCancel = {},
            )
        }
    }
}
