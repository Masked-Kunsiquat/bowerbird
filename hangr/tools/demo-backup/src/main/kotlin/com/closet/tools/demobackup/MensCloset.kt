// A table: one piece or outfit per line reads best.
@file:Suppress("ktlint:standard:max-line-length")

package com.closet.tools.demobackup

import com.closet.tools.demobackup.Closet.Day.CASUAL
import com.closet.tools.demobackup.Closet.Day.DATE
import com.closet.tools.demobackup.Closet.Day.GYM
import com.closet.tools.demobackup.Closet.Day.HIKE
import com.closet.tools.demobackup.Closet.Day.HOME
import com.closet.tools.demobackup.Closet.Day.OCCASION
import com.closet.tools.demobackup.Closet.Day.TRIP
import com.closet.tools.demobackup.Closet.Day.WORK

private const val WORK_TAG = "Work/Business"
private const val SPECIAL = "Special Occasion"
private const val DATE_TAG = "Date Night"
private const val HIKING = "Outdoor/Hiking"

private val all = setOf("All Season")
private val warm = setOf("Spring", "Summer", "Fall")
private val cool = setOf("Spring", "Fall", "Winter")
private val summer = setOf("Summer")
private val cold = setOf("Fall", "Winter")

private val anySeason = setOf("Spring", "Summer", "Fall", "Winter")

/**
 * One man's closet: an office job, dates, the gym, some hiking, and one good suit. Each number is the
 * dataset id whose photo is used; the names and tags are our own and say what the photo shows.
 */
internal val MensCloset = Closet(
    pieces = listOf(
        // Shirts and tops
        piece("white-dress-shirt", 37802, "White dress shirt", "Tops", "Shirt", "White", all, setOf(WORK_TAG, "Formal", SPECIAL), "Cotton", 45),
        piece("white-shirt", 28789, "White button-down shirt", "Tops", "Shirt", "White", all, setOf(WORK_TAG, "Casual"), "Cotton", 35),
        piece("light-blue-shirt", 27174, "Light blue dress shirt", "Tops", "Shirt", "Sky Blue", all, setOf(WORK_TAG), "Cotton", 40),
        piece("blue-shirt", 16344, "Blue office shirt", "Tops", "Shirt", "Sky Blue", all, setOf(WORK_TAG), "Cotton", 38),
        piece("grey-blue-shirt", 17193, "Grey-blue oxford shirt", "Tops", "Shirt", "Grey", all, setOf(WORK_TAG, "Casual"), "Cotton", 42),
        piece("striped-shirt", 17155, "Cream striped shirt", "Tops", "Shirt", "Cream", all, setOf(WORK_TAG), "Cotton", 36, pattern = "Striped"),
        piece("pink-shirt", 6771, "Pink button-down shirt", "Tops", "Shirt", "Pink", warm, setOf("Casual", DATE_TAG), "Cotton", 32),
        piece("checked-shirt", 31050, "Navy checked shirt", "Tops", "Shirt", "Navy", all, setOf("Casual", HIKING), "Cotton", 30, pattern = "Checkered"),
        piece("black-shirt", 10380, "Black fitted shirt", "Tops", "Shirt", "Black", all, setOf(DATE_TAG, "Casual", SPECIAL), "Cotton", 44, favorite = true),
        piece("burgundy-shirt", 13877, "Burgundy shirt", "Tops", "Shirt", "Burgundy", all, setOf(DATE_TAG, "Casual"), "Cotton", 40),
        piece("paisley-shirt", 14675, "Grey paisley shirt", "Tops", "Shirt", "Grey", warm, setOf(DATE_TAG, "Casual"), "Cotton", 38, pattern = "Paisley"),
        piece(
            "block-print-shirt", 30797, "Block-print short-sleeve shirt", "Tops", "Shirt", "Navy", summer,
            setOf(
                "Vacation",
                "Casual",
            ),
            "Cotton", 34, pattern = "Geometric",
        ),
        piece("white-linen-shirt", 30794, "White short-sleeve linen shirt", "Tops", "Shirt", "White", summer, setOf("Vacation", "Casual"), "Linen", 39),
        piece("white-polo", 33936, "White polo", "Tops", "Polo", "White", warm, setOf("Casual", "Vacation"), "Cotton", 28),
        piece("navy-tee", 23869, "Navy tee", "Tops", "T-Shirt", "Navy", warm, setOf("Casual", "Vacation"), "Cotton", 18, favorite = true),
        piece("white-tee", 14314, "White tee", "Tops", "T-Shirt", "White", warm, setOf("Casual", "Vacation"), "Cotton", 18),
        piece("grey-graphic-tee", 4239, "Grey graphic tee", "Tops", "T-Shirt", "Grey", warm, setOf("Casual"), "Cotton", 22, pattern = "Graphic"),
        piece("red-graphic-tee", 8014, "Red graphic tee", "Tops", "T-Shirt", "Red", warm, setOf("Casual"), "Cotton", 22, pattern = "Graphic"),
        piece(
            "blue-graphic-tee", 20384, "Blue graphic tee", "Tops", "T-Shirt", "Royal Blue", warm,
            setOf(
                "Casual",
                "Loungewear",
            ),
            "Cotton", 20, pattern = "Graphic",
        ),
        piece("beige-tee", 2206, "Beige tee", "Tops", "T-Shirt", "Beige", warm, setOf("Casual", HIKING), "Cotton", 18),
        piece("training-tee", 19392, "Black training tee", "Tops", "T-Shirt", "Black", all, setOf("Athletic", HIKING), "Polyester", 26),
        piece("white-sport-tee", 7979, "White sports tee", "Tops", "T-Shirt", "White", all, setOf("Athletic", "Loungewear"), "Cotton", 20, pattern = "Graphic"),
        piece("blue-half-zip", 12730, "Blue half-zip sweater", "Tops", "Sweater", "Royal Blue", cool, setOf("Casual", WORK_TAG), "Wool", 65),
        piece("cream-half-zip", 23137, "Cream half-zip sweater", "Tops", "Sweater", "Cream", cool, setOf("Casual", WORK_TAG), "Wool", 60),
        piece("green-sweater-vest", 19960, "Green sweater vest", "Tops", "Sweater", "Forest Green", cool, setOf(WORK_TAG), "Wool", 48),
        piece("grey-fleece", 23119, "Grey quarter-zip fleece", "Tops", "Sweatshirt", "Grey", cool, setOf(HIKING, "Casual"), "Fleece", 45),
        piece("charcoal-sweatshirt", 18202, "Charcoal sweatshirt", "Tops", "Sweatshirt", "Charcoal", cool, setOf("Casual", "Loungewear"), "Cotton", 42),
        piece("black-hoodie", 15599, "Black hoodie", "Tops", "Hoodie", "Black", cool, setOf("Loungewear", "Casual", "Athletic"), "Cotton", 50, favorite = true),
        piece("blue-hoodie", 14986, "Blue hoodie", "Tops", "Hoodie", "Denim", cool, setOf("Loungewear", "Casual"), "Cotton", 48),
        // Bottoms
        piece(
            "black-dress-trousers", 39797, "Black dress trousers", "Bottoms", "Trousers/Slacks", "Black", all,
            setOf(
                WORK_TAG,
                "Formal",
                SPECIAL,
            ),
            "Wool", 70,
        ),
        piece(
            "charcoal-suit-trousers", 15114, "Charcoal suit trousers", "Bottoms", "Trousers/Slacks", "Charcoal", all,
            setOf(
                WORK_TAG,
                "Formal",
                SPECIAL,
            ),
            "Wool", 90,
        ),
        piece("taupe-trousers", 11266, "Taupe trousers", "Bottoms", "Trousers/Slacks", "Tan", all, setOf(WORK_TAG), "Polyester", 50),
        piece(
            "dark-grey-trousers", 31564, "Dark grey slim trousers", "Bottoms", "Trousers/Slacks", "Charcoal", all,
            setOf(
                WORK_TAG,
                DATE_TAG,
            ),
            "Polyester", 55,
        ),
        piece("khaki-chinos", 41426, "Khaki chinos", "Bottoms", "Chinos", "Tan", all, setOf(WORK_TAG, "Casual", DATE_TAG), "Cotton", 48),
        piece("stone-chinos", 12221, "Stone chinos", "Bottoms", "Chinos", "Beige", warm, setOf(WORK_TAG, "Casual", "Vacation"), "Cotton", 45),
        piece("dark-jeans", 11344, "Dark straight jeans", "Bottoms", "Jeans", "Navy", all, setOf("Casual", DATE_TAG), "Denim", 70, favorite = true),
        piece("faded-jeans", 12758, "Faded blue jeans", "Bottoms", "Jeans", "Denim", all, setOf("Casual"), "Denim", 60),
        piece("black-jeans", 16519, "Washed black jeans", "Bottoms", "Jeans", "Charcoal", all, setOf("Casual", DATE_TAG), "Denim", 65),
        piece("blue-jeans", 18185, "Worn-in blue jeans", "Bottoms", "Jeans", "Denim", all, setOf("Casual", HIKING), "Denim", 55),
        piece("beige-shorts", 51382, "Beige chino shorts", "Bottoms", "Shorts", "Beige", summer, setOf("Casual", "Vacation"), "Cotton", 30),
        piece("brown-shorts", 51378, "Brown chino shorts", "Bottoms", "Shorts", "Brown", summer, setOf("Casual", "Vacation"), "Cotton", 30),
        piece(
            "plaid-shorts", 19431, "Grey plaid shorts", "Bottoms", "Shorts", "Grey", summer,
            setOf(
                "Casual",
                "Vacation",
                HIKING,
            ),
            "Cotton", 32, pattern = "Plaid/Tartan",
        ),
        piece("navy-lounge-shorts", 28143, "Navy lounge shorts", "Bottoms", "Shorts", "Navy", summer, setOf("Loungewear"), "Cotton", 20),
        piece(
            "track-pants", 12811, "Black track pants", "Bottoms", "Joggers/Sweatpants", "Black", all,
            setOf(
                "Athletic",
                "Loungewear",
                HIKING,
            ),
            "Polyester", 38,
        ),
        piece("joggers", 7635, "Charcoal joggers", "Bottoms", "Joggers/Sweatpants", "Charcoal", all, setOf("Loungewear", "Athletic"), "Cotton", 35),
        // Outerwear
        piece("charcoal-suit-jacket", 31733, "Charcoal suit jacket", "Outerwear", "Blazer", "Charcoal", all, setOf("Formal", WORK_TAG, SPECIAL), "Wool", 210),
        piece("black-velvet-blazer", 31742, "Black velvet blazer", "Outerwear", "Blazer", "Black", cool, setOf(DATE_TAG, SPECIAL), "Velvet", 160),
        piece("grey-blazer", 19341, "Grey casual blazer", "Outerwear", "Blazer", "Grey", cool, setOf(WORK_TAG, "Casual", DATE_TAG), "Cotton", 110),
        piece("black-waistcoat", 8581, "Black waistcoat", "Outerwear", "Vest", "Black", all, setOf("Formal", SPECIAL), "Wool", 60),
        piece("navy-rain-jacket", 58526, "Navy rain jacket", "Outerwear", "Raincoat", "Navy", all, setOf("Casual", WORK_TAG, HIKING), "Nylon", 95),
        piece("blue-puffer", 19246, "Blue puffer jacket", "Outerwear", "Jacket", "Denim", cold, setOf("Casual", HIKING), "Nylon", 120),
        piece("grey-jacket", 17628, "Grey quilted jacket", "Outerwear", "Jacket", "Charcoal", cool, setOf(WORK_TAG, "Casual"), "Polyester", 100),
        piece("black-jacket", 22315, "Black quilted jacket", "Outerwear", "Jacket", "Black", cool, setOf("Casual", DATE_TAG, WORK_TAG), "Nylon", 115),
        piece("olive-field-jacket", 15966, "Olive-grey field jacket", "Outerwear", "Jacket", "Olive", setOf("Spring", "Fall"), setOf("Casual"), "Cotton", 85),
        // Gym
        piece("running-shorts", 38566, "Black running shorts", "Activewear", "Athletic Shorts", "Black", all, setOf("Athletic"), "Polyester", 28),
        piece("training-shorts", 10004, "Grey training shorts", "Activewear", "Athletic Shorts", "Charcoal", all, setOf("Athletic"), "Polyester", 28),
        piece("track-jacket", 9981, "Blue track jacket", "Activewear", "Track Jacket", "Royal Blue", cool, setOf("Athletic"), "Polyester", 55),
        // Shoes
        piece("black-derbies", 44736, "Black leather derbies", "Footwear", "Dress Shoes", "Black", all, setOf(WORK_TAG, "Formal", SPECIAL), "Leather", 130),
        piece("brown-monk-straps", 13131, "Brown monk-strap shoes", "Footwear", "Dress Shoes", "Brown", all, setOf(WORK_TAG, SPECIAL), "Leather", 125),
        piece("brown-loafers", 21103, "Brown penny loafers", "Footwear", "Dress Shoes", "Brown", warm, setOf(WORK_TAG, DATE_TAG), "Leather", 110),
        piece(
            "chukka-boots", 4184, "Brown chukka boots", "Footwear", "Boots", "Brown", cool,
            setOf(
                "Casual",
                DATE_TAG,
                WORK_TAG,
            ),
            "Leather", 120, favorite = true,
        ),
        piece("hiking-boots", 22731, "Brown waterproof hiking boots", "Footwear", "Boots", "Brown", all, setOf(HIKING, "Casual"), "Leather", 140),
        piece("winter-boots", 9000, "Brown lined winter boots", "Footwear", "Boots", "Brown", cold, setOf("Casual"), "Leather", 115),
        piece("white-sneakers", 17982, "White leather sneakers", "Footwear", "Sneakers", "White", all, setOf("Casual", DATE_TAG), "Leather", 75),
        piece("grey-suede-sneakers", 49509, "Grey suede sneakers", "Footwear", "Sneakers", "Grey", all, setOf("Casual"), "Suede", 70),
        piece("blue-canvas-sneakers", 26525, "Blue canvas sneakers", "Footwear", "Sneakers", "Denim", warm, setOf("Casual", "Vacation"), "Cotton", 40),
        piece("running-shoes", 25585, "Silver running shoes", "Footwear", "Sneakers", "Grey", all, setOf("Athletic"), "Mesh", 90),
        piece(
            "brown-sandals", 56413, "Brown leather sandals", "Footwear", "Sandals", "Brown", summer,
            setOf(
                "Vacation",
                "Casual",
                "Loungewear",
            ),
            "Leather", 35,
        ),
        // Accessories and bags
        piece("black-belt", 14171, "Black leather belt", "Accessories", "Belt", "Black", all, setOf(WORK_TAG, "Formal", SPECIAL), "Leather", 30),
        piece("brown-belt", 15939, "Brown leather belt", "Accessories", "Belt", "Brown", all, setOf("Casual", WORK_TAG, DATE_TAG), "Leather", 30),
        piece("leather-watch", 45926, "Black leather-strap watch", "Accessories", "Watch", "Black", all, setOf("Casual", WORK_TAG, DATE_TAG), "Leather", 95),
        piece("steel-watch", 45116, "Steel bracelet watch", "Accessories", "Watch", "Grey", all, setOf(WORK_TAG, "Formal", SPECIAL), "Other", 120),
        piece("blue-striped-tie", 17783, "Blue striped tie", "Accessories", "Tie", "Royal Blue", all, setOf(WORK_TAG), "Silk", 25, pattern = "Striped"),
        piece("black-dotted-tie", 18780, "Black dotted tie", "Accessories", "Tie", "Black", all, setOf("Formal", SPECIAL), "Silk", 28, pattern = "Polka Dot"),
        piece("silver-tie", 50311, "Silver tie", "Accessories", "Tie", "Grey", all, setOf("Formal", SPECIAL), "Silk", 28),
        piece("cufflinks", 58842, "Black square cufflinks", "Accessories", "Cufflinks", "Black", all, setOf("Formal", SPECIAL), "Other", 35),
        piece("grey-scarf", 20844, "Grey scarf", "Accessories", "Scarf", "Grey", cold, setOf("Casual", WORK_TAG), "Wool", 28),
        piece("black-beanie", 17533, "Black beanie", "Accessories", "Hat/Cap", "Black", cold, setOf("Casual", HIKING), "Wool", 18),
        piece("black-cap", 19885, "Black cap", "Accessories", "Hat/Cap", "Black", warm, setOf("Casual", "Athletic", HIKING), "Cotton", 20),
        piece("aviators", 28355, "Black aviator sunglasses", "Accessories", "Sunglasses", "Black", warm, setOf("Casual", "Vacation"), "Other", 60),
        piece("black-sunglasses", 23703, "Black square sunglasses", "Accessories", "Sunglasses", "Black", warm, setOf("Casual", "Vacation"), "Other", 80),
        piece("backpack", 8352, "Black backpack", "Bags", "Backpack", "Black", all, setOf("Casual", HIKING), "Nylon", 65),
        piece("duffel", 36042, "Navy duffel bag", "Bags", "Duffel", "Navy", all, setOf("Vacation", "Athletic"), "Cotton", 70),
        piece("laptop-bag", 39935, "Brown laptop bag", "Bags", "Crossbody", "Brown", all, setOf(WORK_TAG), "Leather", 110),
    ),
    outfits = listOf(
        // Office
        outfit("Monday blue", WORK, anySeason, "light-blue-shirt", "dark-grey-trousers", "black-derbies", "black-belt"),
        outfit("Khaki Friday", WORK, warm, "grey-blue-shirt", "khaki-chinos", "brown-loafers", "brown-belt"),
        outfit("White and taupe", WORK, warm, "white-shirt", "taupe-trousers", "brown-monk-straps", "brown-belt"),
        outfit("Summer office", WORK, warm, "striped-shirt", "stone-chinos", "brown-loafers"),
        outfit("Client meeting", WORK, anySeason, "white-dress-shirt", "charcoal-suit-trousers", "charcoal-suit-jacket", "black-derbies", "blue-striped-tie", "black-belt"),
        outfit("Blazer day", WORK, cool, "blue-shirt", "khaki-chinos", "grey-blazer", "chukka-boots", "leather-watch"),
        outfit("Half-zip office", WORK, cool, "light-blue-shirt", "blue-half-zip", "dark-grey-trousers", "grey-jacket", "chukka-boots"),
        outfit("Sweater vest", WORK, cool, "white-shirt", "green-sweater-vest", "taupe-trousers", "grey-jacket", "brown-monk-straps"),
        outfit("Winter commute", WORK, cold, "blue-shirt", "cream-half-zip", "dark-grey-trousers", "black-jacket", "grey-scarf", "chukka-boots"),
        outfit("Rainy commute", WORK, cool, "grey-blue-shirt", "dark-grey-trousers", "navy-rain-jacket", "chukka-boots"),
        // Weekend and errands
        outfit("Navy tee and jeans", CASUAL, warm, "navy-tee", "dark-jeans", "white-sneakers"),
        outfit("Red tee", CASUAL, warm, "red-graphic-tee", "black-jeans", "grey-suede-sneakers"),
        outfit("Graphic tee", CASUAL, warm, "grey-graphic-tee", "faded-jeans", "blue-canvas-sneakers", "black-cap"),
        outfit("Polo and shorts", CASUAL, summer, "white-polo", "brown-shorts", "blue-canvas-sneakers", "black-sunglasses"),
        outfit("Hot day", CASUAL, summer, "white-tee", "beige-shorts", "brown-sandals", "aviators"),
        outfit("Plaid shorts", CASUAL, summer, "navy-tee", "plaid-shorts", "white-sneakers"),
        outfit("Checked shirt", CASUAL, anySeason, "checked-shirt", "blue-jeans", "grey-suede-sneakers"),
        outfit("Field jacket", CASUAL, setOf("Spring", "Fall"), "white-tee", "dark-jeans", "olive-field-jacket", "chukka-boots"),
        outfit("Sweatshirt weekend", CASUAL, cool, "charcoal-sweatshirt", "faded-jeans", "white-sneakers", "black-jacket"),
        outfit("Hoodie errands", CASUAL, cool, "blue-hoodie", "black-jeans", "grey-suede-sneakers"),
        outfit("Snow day", CASUAL, setOf("Winter"), "charcoal-sweatshirt", "dark-jeans", "blue-puffer", "winter-boots", "grey-scarf", "black-beanie"),
        outfit("Wet weekend", CASUAL, cool, "cream-half-zip", "dark-jeans", "navy-rain-jacket", "hiking-boots"),
        // Evenings
        outfit("Date night black", DATE, cool, "black-shirt", "dark-jeans", "chukka-boots", "leather-watch"),
        outfit("Burgundy dinner", DATE, cool, "burgundy-shirt", "dark-grey-trousers", "grey-blazer", "chukka-boots"),
        outfit("Summer dinner", DATE, warm, "pink-shirt", "khaki-chinos", "brown-loafers", "brown-belt"),
        outfit("Paisley night out", DATE, warm, "paisley-shirt", "black-jeans", "white-sneakers"),
        // Dressed up
        outfit("The suit", OCCASION, anySeason, "white-dress-shirt", "charcoal-suit-trousers", "charcoal-suit-jacket", "black-derbies", "silver-tie", "black-belt", "cufflinks"),
        outfit("Waistcoat wedding", OCCASION, anySeason, "white-dress-shirt", "black-dress-trousers", "black-waistcoat", "black-derbies", "black-dotted-tie", "steel-watch"),
        outfit("Holiday party", OCCASION, setOf("Winter"), "black-shirt", "black-dress-trousers", "black-velvet-blazer", "black-derbies"),
        // Gym, trails, trips and the couch
        outfit("Gym", GYM, anySeason, "training-tee", "training-shorts", "running-shoes"),
        outfit("Morning run", GYM, warm, "white-sport-tee", "running-shorts", "running-shoes", "black-cap"),
        outfit("Cold run", GYM, cool, "training-tee", "track-pants", "track-jacket", "running-shoes"),
        outfit("Summer trail", HIKE, summer, "beige-tee", "plaid-shorts", "hiking-boots", "backpack"),
        outfit("Fall trail", HIKE, cool, "training-tee", "grey-fleece", "blue-jeans", "navy-rain-jacket", "hiking-boots", "backpack"),
        outfit("Beach walk", TRIP, summer, "white-linen-shirt", "beige-shorts", "brown-sandals", "aviators"),
        outfit("Old town", TRIP, summer, "block-print-shirt", "stone-chinos", "blue-canvas-sneakers", "black-sunglasses"),
        outfit("Couch", HOME, cool, "black-hoodie", "joggers"),
        outfit("Summer couch", HOME, summer, "blue-graphic-tee", "navy-lounge-shorts"),
    ),
    dirty = setOf("faded-jeans", "training-tee", "blue-shirt"),
)
