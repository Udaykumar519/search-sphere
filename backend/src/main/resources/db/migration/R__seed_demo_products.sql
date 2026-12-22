-- Demo data: 48 product types x 5 brands x 12 variants = 2,880 products.
-- Only fills an empty table, so it never overwrites edited products.
WITH types (category, noun, base_price, tags, summary) AS (VALUES
    ('Footwear', 'Trail Running Shoes', 85, ARRAY['running','outdoor'], 'Deep-grip shoes for muddy and rocky trails'),
    ('Footwear', 'Road Running Shoes', 90, ARRAY['running','training'], 'Cushioned shoes for daily road miles'),
    ('Footwear', 'Hiking Boots', 120, ARRAY['hiking','outdoor'], 'Supportive boots for long days on uneven ground'),
    ('Footwear', 'Leather Sneakers', 75, ARRAY['casual','leather'], 'Clean low-top sneakers for everyday wear'),
    ('Footwear', 'Slip-On Loafers', 70, ARRAY['formal','leather'], 'Easy slip-on shoes for the office'),
    ('Footwear', 'Sport Sandals', 45, ARRAY['summer','outdoor'], 'Quick-drying sandals with adjustable straps'),
    ('Footwear', 'Football Boots', 80, ARRAY['football','training'], 'Studded boots for firm natural grass'),
    ('Footwear', 'Winter Boots', 110, ARRAY['winter','waterproof'], 'Insulated boots for snow and slush'),
    ('Electronics', 'Wireless Headphones', 130, ARRAY['audio','bluetooth'], 'Over-ear headphones with noise cancellation'),
    ('Electronics', 'Wireless Earbuds', 80, ARRAY['audio','bluetooth'], 'Pocketable earbuds with a charging case'),
    ('Electronics', 'Mechanical Keyboard', 100, ARRAY['typing','usb-c'], 'Tactile keyboard with replaceable keycaps'),
    ('Electronics', 'Wireless Mouse', 40, ARRAY['office','bluetooth'], 'Comfortable mouse with quiet buttons'),
    ('Electronics', 'Portable Speaker', 65, ARRAY['audio','travel'], 'Splash-resistant speaker for home and travel'),
    ('Electronics', 'Smart Watch', 180, ARRAY['fitness','wearable'], 'Watch with heart-rate tracking and notifications'),
    ('Electronics', 'Power Bank', 35, ARRAY['charging','travel'], 'Portable battery that charges two devices at once'),
    ('Electronics', '27-inch Monitor', 240, ARRAY['office','display'], 'Sharp display with a height-adjustable stand'),
    ('Kitchen', 'Cast Iron Skillet', 38, ARRAY['cooking','cookware'], 'Pre-seasoned pan for hob and oven'),
    ('Kitchen', 'Chef Knife', 55, ARRAY['cooking','cutlery'], 'All-purpose knife with a balanced handle'),
    ('Kitchen', 'Electric Kettle', 42, ARRAY['tea','appliance'], 'Fast-boil kettle with automatic shut-off'),
    ('Kitchen', 'Espresso Machine', 260, ARRAY['coffee','appliance'], 'Home espresso maker with a steam wand'),
    ('Kitchen', 'Countertop Blender', 85, ARRAY['smoothies','appliance'], 'Powerful blender for smoothies and soups'),
    ('Kitchen', 'Stand Mixer', 220, ARRAY['baking','appliance'], 'Mixer with whisk, paddle and dough hook'),
    ('Kitchen', 'Glass Food Containers', 28, ARRAY['storage','meal-prep'], 'Stackable containers with leakproof lids'),
    ('Kitchen', 'Bamboo Cutting Board', 24, ARRAY['cooking','wood'], 'Reversible board with a juice groove'),
    ('Outdoors', 'Two-Person Tent', 150, ARRAY['camping','waterproof'], 'Easy-pitch tent for three-season camping'),
    ('Outdoors', 'Sleeping Bag', 85, ARRAY['camping','insulated'], 'Warm sleeping bag that packs down small'),
    ('Outdoors', 'Hiking Backpack', 95, ARRAY['hiking','travel'], 'Ventilated pack with a rain cover'),
    ('Outdoors', 'Steel Water Bottle', 24, ARRAY['hiking','insulated'], 'Insulated bottle that keeps drinks cold for hours'),
    ('Outdoors', 'Camping Stove', 50, ARRAY['camping','cooking'], 'Compact gas stove for quick meals outside'),
    ('Outdoors', 'LED Headlamp', 30, ARRAY['camping','lighting'], 'Rechargeable headlamp with a red-light mode'),
    ('Outdoors', 'Trekking Poles', 48, ARRAY['hiking','folding'], 'Adjustable poles with cushioned grips'),
    ('Outdoors', 'Folding Camp Chair', 40, ARRAY['camping','furniture'], 'Sturdy chair that folds into a carry bag'),
    ('Home', 'Desk Lamp', 38, ARRAY['lighting','office'], 'Dimmable lamp with an adjustable arm'),
    ('Home', 'Cotton Bed Sheets', 60, ARRAY['bedroom','cotton'], 'Breathable sheet set with deep pockets'),
    ('Home', 'Memory Foam Pillow', 35, ARRAY['bedroom','sleep'], 'Contoured pillow that supports the neck'),
    ('Home', 'Throw Blanket', 32, ARRAY['living-room','soft'], 'Soft woven blanket for the sofa'),
    ('Home', 'Office Chair', 190, ARRAY['office','furniture'], 'Ergonomic chair with lumbar support'),
    ('Home', 'Bookshelf', 110, ARRAY['furniture','storage'], 'Five-tier shelf for books and plants'),
    ('Home', 'Air Purifier', 140, ARRAY['appliance','air-quality'], 'Quiet purifier with a replaceable filter'),
    ('Home', 'Bath Towel Set', 40, ARRAY['bathroom','cotton'], 'Absorbent towels that dry quickly'),
    ('Fitness', 'Yoga Mat', 32, ARRAY['yoga','stretching'], 'Non-slip mat with extra cushioning'),
    ('Fitness', 'Adjustable Dumbbells', 170, ARRAY['strength','home-gym'], 'Space-saving dumbbells with quick weight changes'),
    ('Fitness', 'Resistance Bands', 22, ARRAY['strength','travel'], 'Set of five bands from light to heavy'),
    ('Fitness', 'Foam Roller', 26, ARRAY['recovery','stretching'], 'Textured roller for sore muscles'),
    ('Fitness', 'Kettlebell', 45, ARRAY['strength','home-gym'], 'Coated kettlebell with a wide handle'),
    ('Fitness', 'Jump Rope', 15, ARRAY['cardio','travel'], 'Tangle-free rope with adjustable length'),
    ('Fitness', 'Exercise Bike', 320, ARRAY['cardio','home-gym'], 'Quiet indoor bike with adjustable resistance'),
    ('Fitness', 'Gym Bag', 42, ARRAY['travel','training'], 'Roomy bag with a separate shoe pocket')
),
brands (category, brand, brand_factor) AS (VALUES
    ('Footwear', 'Northpeak', 1.10), ('Footwear', 'Stridewell', 1.00), ('Footwear', 'Fernway', 0.85),
    ('Footwear', 'Solebridge', 0.95), ('Footwear', 'Kaldera', 1.30),
    ('Electronics', 'Auralis', 1.25), ('Electronics', 'Keyforge', 1.10), ('Electronics', 'Voltmere', 0.90),
    ('Electronics', 'Pixelnest', 1.00), ('Electronics', 'Lumatek', 0.80),
    ('Kitchen', 'Hearthline', 1.15), ('Kitchen', 'Copperleaf', 1.30), ('Kitchen', 'Simmerly', 0.90),
    ('Kitchen', 'Oakspoon', 1.00), ('Kitchen', 'Brewhaven', 1.05),
    ('Outdoors', 'Northpeak', 1.15), ('Outdoors', 'Campfolk', 0.90), ('Outdoors', 'Ridgeback', 1.05),
    ('Outdoors', 'Wildmere', 1.00), ('Outdoors', 'Terravon', 1.25),
    ('Home', 'Nestwood', 1.00), ('Home', 'Lumatek', 0.85), ('Home', 'Softhaven', 1.10),
    ('Home', 'Birchlane', 1.20), ('Home', 'Calmora', 0.95),
    ('Fitness', 'Stridewell', 1.00), ('Fitness', 'Ironvale', 1.20), ('Fitness', 'Flexora', 0.85),
    ('Fitness', 'Corepulse', 1.05), ('Fitness', 'Movanta', 0.95)
),
variants (variant, variant_factor, highlight) AS (VALUES
    ('Essential', 0.70, 'A simple, dependable choice.'),
    ('Everyday', 0.80, 'Made for daily use.'),
    ('Lite', 0.85, 'A lighter version that is easy to handle.'),
    ('Compact', 0.90, 'A space-saving design.'),
    ('Classic', 1.00, 'A long-standing favourite.'),
    ('Select', 1.10, 'Upgraded materials throughout.'),
    ('Plus', 1.20, 'Adds a few useful extras.'),
    ('Advanced', 1.35, 'Built for demanding users.'),
    ('Pro', 1.50, 'Designed for heavy, regular use.'),
    ('Signature', 1.65, 'Finished with extra attention to detail.'),
    ('Premium', 1.80, 'High-grade materials and finish.'),
    ('Elite', 2.10, 'The top of the range.')
),
combined AS (
    SELECT t.*, b.brand, v.highlight,
           b.brand || ' ' || v.variant || ' ' || t.noun AS name,
           floor(t.base_price * b.brand_factor * v.variant_factor) + 0.99 AS price,
           -- A stable pseudo-random number, so every machine gets the same catalogue.
           ('x' || substr(md5(b.brand || v.variant || t.noun), 1, 7))::bit(28)::int AS n
    FROM types t
    JOIN brands b USING (category)
    CROSS JOIN variants v
)
INSERT INTO products (name, description, brand, category, price, rating, in_stock, tags, created_at, updated_at)
SELECT name, summary || '. ' || highlight, brand, category, price,
       round(3.0 + (n % 21) / 10.0, 1), n % 8 <> 0, tags, created, created
FROM (SELECT *, timestamptz '2026-12-01 09:00:00+00' - make_interval(mins => n % 525600) AS created FROM combined) seeded
WHERE NOT EXISTS (SELECT 1 FROM products)
ORDER BY n;
