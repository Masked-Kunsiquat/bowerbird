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
private const val DRESSES = "Dresses & Jumpsuits"

private val all = setOf("All Season")
private val warm = setOf("Spring", "Summer", "Fall")
private val cool = setOf("Spring", "Fall", "Winter")
private val summer = setOf("Summer")
private val cold = setOf("Fall", "Winter")

private val anySeason = setOf("Spring", "Summer", "Fall", "Winter")

/**
 * One woman's closet: an office job, dresses for work, dates and weddings, the gym and some hiking. Each number is
 * the dataset id whose photo is used; the names and tags are our own and say what the photo shows.
 */
internal val WomensCloset = Closet(
    pieces = listOf(
        // Tops
        piece("blue-shirt", 32393, "Light blue button-down shirt", "Tops", "Shirt", "Sky Blue", all, setOf(WORK_TAG, "Casual"), "Cotton", 42),
        piece("white-shirt", 11375, "White fitted shirt", "Tops", "Shirt", "White", all, setOf(WORK_TAG, "Formal"), "Cotton", 40, favorite = true),
        piece("plaid-shirt", 20134, "Navy and red plaid shirt", "Tops", "Shirt", "Navy", all, setOf("Casual", HIKING), "Cotton", 36, pattern = "Plaid/Tartan"),
        piece("coral-blouse", 43921, "Coral boat-neck blouse", "Tops", "Blouse", "Orange", warm, setOf(WORK_TAG, DATE_TAG), "Chiffon", 38),
        piece("print-blouse", 11017, "Blue ditsy-print blouse", "Tops", "Blouse", "Denim", all, setOf(WORK_TAG, "Casual"), "Cotton", 35, pattern = "Floral"),
        piece("green-blouse", 41776, "Green cap-sleeve blouse", "Tops", "Blouse", "Forest Green", warm, setOf("Casual", WORK_TAG), "Cotton", 30),
        piece("blush-top", 57155, "Blush off-shoulder top", "Tops", "Blouse", "Pink", warm, setOf(DATE_TAG, "Casual"), "Rayon/Viscose", 34),
        piece("black-tee", 2557, "Black tee", "Tops", "T-Shirt", "Black", warm, setOf("Casual", "Vacation"), "Cotton", 18, favorite = true),
        piece("pink-tee", 1651, "Pale pink tee", "Tops", "T-Shirt", "Pink", warm, setOf("Casual", "Loungewear"), "Cotton", 18),
        piece("slogan-tee", 3067, "Grey slogan tee", "Tops", "T-Shirt", "Grey", warm, setOf("Casual", "Loungewear"), "Cotton", 20, pattern = "Graphic"),
        piece(
            "white-graphic-tee", 12545, "White graphic tee", "Tops", "T-Shirt", "White", warm,
            setOf(
                "Casual",
                "Vacation",
            ),
            "Cotton", 22, pattern = "Graphic",
        ),
        piece("striped-tee", 43533, "Rainbow striped tee", "Tops", "T-Shirt", "White", warm, setOf("Casual", "Vacation"), "Cotton", 24, pattern = "Striped"),
        piece("black-tank", 2564, "Black tank", "Tops", "Tank Top", "Black", summer, setOf("Casual", "Vacation"), "Cotton", 15),
        piece("yellow-cami", 10499, "Yellow camisole", "Tops", "Tank Top", "Yellow", summer, setOf("Casual", "Vacation"), "Cotton", 20),
        piece("blue-sweater", 20299, "Blue V-neck sweater", "Tops", "Sweater", "Royal Blue", cool, setOf(WORK_TAG, "Casual"), "Wool", 55),
        piece(
            "grey-sweater", 21134, "Grey long button-neck sweater", "Tops", "Sweater", "Grey", cool,
            setOf(
                "Casual",
                "Loungewear",
            ),
            "Wool", 52, favorite = true,
        ),
        piece("coral-sweater", 14091, "Coral V-neck sweater", "Tops", "Sweater", "Orange", cool, setOf("Casual"), "Cotton", 45),
        piece(
            "green-striped-sweater", 14092, "Green striped sweater", "Tops", "Sweater", "Forest Green", cool,
            setOf(
                "Casual",
            ),
            "Wool", 45, pattern = "Striped",
        ),
        piece("black-cardigan", 18724, "Black cardigan", "Tops", "Cardigan", "Black", cool, setOf(WORK_TAG, "Casual", DATE_TAG), "Wool", 50),
        piece("olive-hoodie", 19639, "Olive zip hoodie", "Tops", "Hoodie", "Olive", cool, setOf("Casual", "Loungewear", HIKING), "Cotton", 48),
        piece("blue-hoodie", 18960, "Blue zip hoodie", "Tops", "Hoodie", "Royal Blue", cool, setOf("Loungewear", "Casual", "Athletic"), "Cotton", 48),
        piece("black-training-tee", 25042, "Black training tee", "Tops", "T-Shirt", "Charcoal", all, setOf("Athletic", HIKING), "Polyester", 28),
        piece("blue-training-tee", 25026, "Bright blue training tee", "Tops", "T-Shirt", "Sky Blue", all, setOf("Athletic"), "Polyester", 28),
        piece("running-half-zip", 22579, "Charcoal running half-zip", "Tops", "Sweatshirt", "Charcoal", cool, setOf("Athletic", HIKING), "Polyester", 55),
        // Bottoms
        piece("black-trousers", 27905, "Black slim trousers", "Bottoms", "Trousers/Slacks", "Black", all, setOf(WORK_TAG, "Formal"), "Polyester", 55),
        piece("grey-trousers", 27904, "Grey slim trousers", "Bottoms", "Trousers/Slacks", "Grey", all, setOf(WORK_TAG), "Polyester", 55),
        piece("grey-pencil-skirt", 26364, "Grey pencil skirt", "Bottoms", "Skirt", "Grey", all, setOf(WORK_TAG), "Polyester", 45),
        piece("black-skirt", 10366, "Black A-line skirt", "Bottoms", "Skirt", "Black", all, setOf(WORK_TAG, DATE_TAG, "Formal"), "Polyester", 42),
        piece("denim-skirt", 26863, "Denim mini skirt", "Bottoms", "Skirt", "Denim", warm, setOf("Casual", "Vacation"), "Denim", 38),
        piece("dark-jeans", 51506, "Dark skinny jeans", "Bottoms", "Jeans", "Navy", all, setOf("Casual", DATE_TAG), "Denim", 65, favorite = true),
        piece("light-jeans", 52555, "Light skinny jeans", "Bottoms", "Jeans", "Denim", all, setOf("Casual"), "Denim", 60),
        piece("black-jeans", 26989, "Black skinny jeans", "Bottoms", "Jeans", "Black", all, setOf("Casual", DATE_TAG), "Denim", 40),
        piece("olive-shorts", 57216, "Olive cuffed shorts", "Bottoms", "Shorts", "Olive", summer, setOf("Casual", "Vacation", HIKING), "Cotton", 32),
        piece("white-shorts", 27011, "White knee-length shorts", "Bottoms", "Shorts", "White", summer, setOf("Casual", "Vacation"), "Cotton", 34),
        piece("training-capris", 2306, "Black training capris", "Bottoms", "Leggings", "Black", all, setOf("Athletic", HIKING), "Spandex/Elastane", 40),
        piece("track-pants", 17930, "Black track pants", "Bottoms", "Joggers/Sweatpants", "Black", all, setOf("Athletic", "Loungewear", HIKING), "Cotton", 38),
        piece("grey-sweatpants", 7560, "Slate grey sweatpants", "Bottoms", "Joggers/Sweatpants", "Grey", all, setOf("Loungewear", "Athletic"), "Cotton", 36),
        piece("lounge-capris", 27425, "Navy lounge capris", "Bottoms", "Joggers/Sweatpants", "Navy", warm, setOf("Loungewear"), "Cotton", 22),
        // Dresses
        piece("black-shift", 54974, "Black shift dress", DRESSES, "Dress", "Black", all, setOf(WORK_TAG, DATE_TAG), "Polyester", 70, favorite = true),
        piece("plaid-dress", 33976, "Navy plaid shift dress", DRESSES, "Dress", "Navy", all, setOf(WORK_TAG), "Cotton", 65, pattern = "Plaid/Tartan"),
        piece("cobalt-wrap", 39716, "Cobalt wrap dress", DRESSES, "Dress", "Royal Blue", all, setOf(WORK_TAG, DATE_TAG), "Jersey", 75),
        piece("olive-shirtdress", 59985, "Olive belted shirtdress", DRESSES, "Dress", "Olive", warm, setOf("Casual", WORK_TAG), "Cotton", 62),
        piece(
            "floral-sundress", 38832, "White floral sundress", DRESSES, "Dress", "White", summer,
            setOf(
                "Casual",
                "Vacation",
                DATE_TAG,
            ),
            "Cotton", 55, pattern = "Floral",
        ),
        piece("yellow-sundress", 37911, "Pale yellow loose dress", DRESSES, "Dress", "Yellow", summer, setOf("Casual", "Vacation"), "Cotton", 48),
        piece("teal-dress", 57060, "Teal lace dress", DRESSES, "Dress", "Teal", warm, setOf(DATE_TAG, SPECIAL), "Cotton", 85),
        piece(
            "sequin-dress", 59995, "Black sequin long-sleeve dress", DRESSES, "Dress", "Black", cold,
            setOf(
                SPECIAL,
                "Formal",
            ),
            "Polyester", 120, pattern = "Other",
        ),
        piece("halter-dress", 59968, "Black halter dress", DRESSES, "Dress", "Black", all, setOf("Formal", SPECIAL), "Chiffon", 130),
        piece(
            "print-cocktail", 59981, "Black and purple cocktail dress", DRESSES, "Dress", "Black", all,
            setOf(
                SPECIAL,
                "Formal",
                DATE_TAG,
            ),
            "Satin", 125, pattern = "Abstract",
        ),
        // Outerwear
        piece("black-blazer", 6891, "Black open blazer", "Outerwear", "Blazer", "Black", all, setOf(WORK_TAG, "Formal", DATE_TAG, SPECIAL), "Polyester", 95),
        piece("grey-blazer", 18957, "Grey knit blazer", "Outerwear", "Blazer", "Grey", cool, setOf(WORK_TAG, "Casual"), "Wool", 90),
        piece(
            "trench", 6889, "Cream trench coat", "Outerwear", "Trench Coat", "Cream", cool,
            setOf(
                WORK_TAG,
                "Casual",
                DATE_TAG,
                "Formal",
                SPECIAL,
            ),
            "Cotton", 140,
        ),
        piece("denim-jacket", 8478, "Light denim moto jacket", "Outerwear", "Jacket", "Sky Blue", warm, setOf("Casual"), "Denim", 75),
        piece("black-puffer", 19330, "Black puffer jacket", "Outerwear", "Jacket", "Black", cold, setOf("Casual", WORK_TAG, HIKING), "Nylon", 120),
        piece("cream-padded", 17912, "Cream padded jacket", "Outerwear", "Jacket", "Cream", cold, setOf("Casual"), "Nylon", 100),
        piece(
            "purple-rain-jacket", 25025, "Purple hooded rain jacket", "Outerwear", "Raincoat", "Purple", all,
            setOf(
                "Casual",
                HIKING,
                "Athletic",
            ),
            "Nylon", 95,
        ),
        // Gym
        piece("white-sports-bra", 10716, "White sports bra", "Activewear", "Sports Bra", "White", all, setOf("Athletic"), "Spandex/Elastane", 30),
        piece("grey-sports-bra", 27433, "Grey sports bra", "Activewear", "Sports Bra", "Grey", all, setOf("Athletic"), "Spandex/Elastane", 28),
        piece("running-shorts", 30638, "Charcoal running shorts", "Activewear", "Athletic Shorts", "Charcoal", all, setOf("Athletic"), "Polyester", 30),
        piece("track-jacket", 31443, "Red track jacket", "Activewear", "Track Jacket", "Red", cool, setOf("Athletic"), "Polyester", 58),
        // Shoes
        piece(
            "black-flats", 25017, "Black ballet flats", "Footwear", "Dress Shoes", "Black", warm,
            setOf(
                WORK_TAG,
                "Casual",
                "Formal",
            ),
            "Leather", 60, favorite = true,
        ),
        piece("taupe-pumps", 14454, "Taupe peep-toe pumps", "Footwear", "Dress Shoes", "Tan", all, setOf(WORK_TAG, DATE_TAG, SPECIAL), "Suede", 75),
        piece(
            "black-heels", 53128, "Black Mary Jane heels", "Footwear", "Dress Shoes", "Black", all,
            setOf(
                WORK_TAG,
                "Formal",
                DATE_TAG,
                SPECIAL,
            ),
            "Leather", 85,
        ),
        piece("black-oxfords", 59055, "Black lace-up oxfords", "Footwear", "Dress Shoes", "Black", all, setOf(WORK_TAG, "Casual"), "Leather", 80),
        piece("gold-heels", 56877, "Gold heeled sandals", "Footwear", "Sandals", "Tan", warm, setOf(SPECIAL, "Formal"), "Faux Leather", 65),
        piece(
            "silver-sandals", 39192, "Silver strappy flat sandals", "Footwear", "Sandals", "Grey", summer,
            setOf(
                "Casual",
                "Vacation",
                "Loungewear",
            ),
            "Faux Leather", 40,
        ),
        piece("brown-sandals", 33099, "Brown strappy sandals", "Footwear", "Sandals", "Brown", summer, setOf("Vacation", "Casual", DATE_TAG), "Leather", 45),
        piece("ankle-boots", 15495, "Black heeled ankle boots", "Footwear", "Boots", "Black", cool, setOf(DATE_TAG, WORK_TAG, "Casual"), "Suede", 110),
        piece("grey-boots", 57851, "Grey flat ankle boots", "Footwear", "Boots", "Grey", cool, setOf("Casual"), "Suede", 85),
        piece("winter-boots", 13360, "Tan lined winter boots", "Footwear", "Boots", "Tan", cold, setOf("Casual"), "Leather", 140),
        piece("white-sneakers", 35706, "White leather sneakers", "Footwear", "Sneakers", "White", all, setOf("Casual", "Vacation"), "Leather", 70),
        piece("black-sneakers", 12824, "Black casual sneakers", "Footwear", "Sneakers", "Charcoal", all, setOf("Casual"), "Cotton", 55),
        piece("running-shoes", 43356, "Charcoal and pink running shoes", "Footwear", "Sneakers", "Charcoal", all, setOf("Athletic"), "Mesh", 95),
        piece("trail-shoes", 5378, "Grey trail shoes", "Footwear", "Sneakers", "Grey", all, setOf(HIKING), "Mesh", 80),
        // Accessories and bags
        piece("silver-watch", 51566, "Silver mesh watch", "Accessories", "Watch", "Grey", all, setOf("Casual", WORK_TAG, DATE_TAG), "Other", 90),
        piece("crystal-earrings", 52181, "Crystal drop earrings", "Accessories", "Jewelry", "White", all, setOf("Formal", SPECIAL, DATE_TAG), "Other", 40),
        piece("silver-necklace", 48335, "Silver disc necklace", "Accessories", "Jewelry", "Grey", all, setOf(DATE_TAG, SPECIAL), "Other", 35),
        piece("black-belt", 20996, "Black studded belt", "Accessories", "Belt", "Black", all, setOf("Casual"), "Leather", 25),
        piece("black-scarf", 20054, "Charcoal knit scarf", "Accessories", "Scarf", "Charcoal", cold, setOf("Casual", WORK_TAG), "Wool", 28),
        piece("green-scarf", 25938, "Green fringed scarf", "Accessories", "Scarf", "Teal", cold, setOf("Casual"), "Cotton", 22),
        piece("purple-beanie", 20062, "Lilac knit beanie", "Accessories", "Hat/Cap", "Purple", cold, setOf("Casual", HIKING), "Wool", 18),
        piece("grey-cap", 7739, "Grey cap", "Accessories", "Hat/Cap", "Grey", warm, setOf("Casual", "Athletic", HIKING), "Cotton", 18),
        piece("sunglasses", 38180, "Brown oversized sunglasses", "Accessories", "Sunglasses", "Brown", warm, setOf("Casual", "Vacation"), "Other", 75),
        piece("work-bag", 25155, "Black structured handbag", "Bags", "Tote", "Black", all, setOf(WORK_TAG), "Leather", 130),
        piece("brown-bag", 47372, "Brown shoulder bag", "Bags", "Tote", "Brown", all, setOf("Casual"), "Leather", 90),
        piece("beach-tote", 37416, "Cream canvas tote", "Bags", "Tote", "Cream", summer, setOf("Vacation", "Casual"), "Cotton", 40),
        piece("quilted-bag", 42867, "Black quilted crossbody", "Bags", "Crossbody", "Black", all, setOf("Casual", DATE_TAG), "Leather", 85),
        piece("silver-clutch", 33373, "Silver clutch", "Bags", "Crossbody", "Grey", all, setOf("Formal", SPECIAL), "Faux Leather", 45),
        piece("backpack", 25883, "Olive backpack", "Bags", "Backpack", "Olive", all, setOf("Casual", HIKING), "Nylon", 60),
        // Swimwear
        piece("swimsuit", 42969, "Brown one-piece swimsuit", "Swimwear", "One-Piece", "Brown", summer, setOf("Vacation"), "Spandex/Elastane", 50),
    ),
    outfits = listOf(
        // Office
        outfit("Blue shirt and black", WORK, warm, "blue-shirt", "black-trousers", "black-flats", "work-bag"),
        outfit("Pencil skirt", WORK, anySeason, "white-shirt", "grey-pencil-skirt", "black-heels", "work-bag"),
        outfit("Presentation", WORK, anySeason, "white-shirt", "black-trousers", "black-blazer", "black-heels"),
        outfit("Coral at the office", WORK, warm, "coral-blouse", "grey-trousers", "taupe-pumps"),
        outfit("Green blouse", WORK, warm, "green-blouse", "black-skirt", "black-flats"),
        outfit("Black shift", WORK, anySeason, "black-shift", "taupe-pumps", "silver-watch"),
        outfit("Plaid dress", WORK, cool, "plaid-dress", "black-cardigan", "ankle-boots"),
        outfit("Wrap dress", WORK, anySeason, "cobalt-wrap", "black-heels", "work-bag"),
        outfit("Shirtdress", WORK, warm, "olive-shirtdress", "taupe-pumps"),
        outfit("Blue sweater", WORK, cool, "blue-sweater", "grey-trousers", "trench", "black-oxfords"),
        outfit("Print blouse and blazer", WORK, cool, "print-blouse", "black-trousers", "grey-blazer", "black-oxfords"),
        outfit("Winter commute", WORK, cold, "blue-sweater", "black-trousers", "black-puffer", "black-scarf", "ankle-boots"),
        // Weekend and errands
        outfit("Black tee and jeans", CASUAL, warm, "black-tee", "light-jeans", "white-sneakers"),
        outfit("Pink tee", CASUAL, warm, "pink-tee", "dark-jeans", "black-flats"),
        outfit("Denim jacket", CASUAL, warm, "white-graphic-tee", "black-jeans", "denim-jacket", "black-sneakers"),
        outfit("Denim skirt", CASUAL, warm, "striped-tee", "denim-skirt", "white-sneakers"),
        outfit("Hot day", CASUAL, summer, "yellow-cami", "white-shorts", "silver-sandals", "sunglasses"),
        outfit("Tank and shorts", CASUAL, summer, "black-tank", "olive-shorts", "brown-sandals"),
        outfit("Sundress Saturday", CASUAL, summer, "floral-sundress", "silver-sandals"),
        outfit("Plaid shirt", CASUAL, cool, "plaid-shirt", "dark-jeans", "grey-boots"),
        outfit("Long grey sweater", CASUAL, cool, "grey-sweater", "black-jeans", "ankle-boots", "quilted-bag"),
        outfit("Coral sweater", CASUAL, cool, "coral-sweater", "light-jeans", "white-sneakers"),
        outfit("Striped sweater", CASUAL, cold, "green-striped-sweater", "dark-jeans", "cream-padded", "winter-boots"),
        outfit("Snow day", CASUAL, setOf("Winter"), "grey-sweater", "dark-jeans", "black-puffer", "winter-boots", "green-scarf", "purple-beanie"),
        outfit("Rainy errands", CASUAL, cool, "olive-hoodie", "dark-jeans", "purple-rain-jacket", "black-sneakers"),
        // Evenings
        outfit("Blush date", DATE, warm, "blush-top", "dark-jeans", "taupe-pumps"),
        outfit("Black shift night out", DATE, anySeason, "black-shift", "black-heels", "silver-necklace"),
        outfit("Teal lace", DATE, warm, "teal-dress", "taupe-pumps", "silver-necklace"),
        outfit("Cardigan date", DATE, cool, "black-cardigan", "dark-jeans", "ankle-boots", "quilted-bag"),
        outfit("Summer dinner", DATE, summer, "floral-sundress", "brown-sandals", "quilted-bag"),
        // Dressed up
        outfit("Halter and gold", OCCASION, warm, "halter-dress", "gold-heels", "crystal-earrings", "silver-clutch"),
        outfit("Cocktail dress", OCCASION, anySeason, "print-cocktail", "black-heels", "crystal-earrings"),
        outfit("Sequin party", OCCASION, setOf("Winter"), "sequin-dress", "black-heels", "trench", "silver-clutch"),
        // Gym, trails, trips and the couch
        outfit("Gym", GYM, anySeason, "black-training-tee", "grey-sports-bra", "training-capris", "running-shoes"),
        outfit("Morning run", GYM, warm, "blue-training-tee", "white-sports-bra", "running-shorts", "running-shoes", "grey-cap"),
        outfit("Cold run", GYM, cool, "running-half-zip", "track-pants", "running-shoes"),
        outfit("Summer trail", HIKE, summer, "black-training-tee", "olive-shorts", "trail-shoes", "backpack"),
        outfit("Fall trail", HIKE, cool, "running-half-zip", "track-pants", "purple-rain-jacket", "trail-shoes", "backpack"),
        outfit("Beach day", TRIP, summer, "yellow-sundress", "brown-sandals", "sunglasses", "beach-tote"),
        outfit("Old town", TRIP, summer, "striped-tee", "white-shorts", "white-sneakers", "sunglasses"),
        outfit("Couch", HOME, cool, "blue-hoodie", "grey-sweatpants"),
        outfit("Summer couch", HOME, warm, "slogan-tee", "lounge-capris"),
    ),
    dirty = setOf("light-jeans", "black-training-tee", "white-shirt"),
)
