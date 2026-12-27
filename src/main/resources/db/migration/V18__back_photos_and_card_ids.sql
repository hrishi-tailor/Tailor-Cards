-- Back photos and official card links for the existing listings. Every change checks the current value first, so a
-- row that was edited in the admin, or a database without these listings, is left alone.

-- The seller's photo of each item's back, shown after the front. Only for listings that still use the matching front.
INSERT INTO product_photos (product_id, position, url)
SELECT p.id,
       (SELECT COALESCE(MAX(ph.position) + 1, 0) FROM product_photos ph WHERE ph.product_id = p.id),
       '/images/' || CAST(p.id AS VARCHAR(20)) || '-back.jpg'
FROM products p
WHERE p.id IN (12, 13, 14, 16, 17, 18, 19, 21, 22, 24, 25, 26, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38, 39, 41, 42,
               43, 44, 45, 46, 47, 48, 50, 51, 52, 53, 54, 55, 56, 57, 58, 59, 60, 63, 64, 65, 66, 67, 69, 70)
  AND (p.image_url = '/images/' || CAST(p.id AS VARCHAR(20)) || '-front.jpg'
       OR EXISTS (SELECT 1 FROM product_photos f WHERE f.product_id = p.id
                  AND f.url = '/images/' || CAST(p.id AS VARCHAR(20)) || '-front.jpg'))
  AND NOT EXISTS (SELECT 1 FROM product_photos b WHERE b.product_id = p.id
                  AND b.url = '/images/' || CAST(p.id AS VARCHAR(20)) || '-back.jpg');

-- Names that left out "Mega", which is part of the official card name
UPDATE products SET name = 'Mega Dragonite EX' WHERE name = 'Dragonite EX' AND card_set = 'Ascended Heroes' AND card_number = '271/217';
UPDATE products SET name = 'Mega Charizard EX' WHERE name = 'Charizard EX' AND card_set = 'Flashfire' AND card_number = '108/106';

-- Official card ids (checked on TCGdex), so these cards get daily market prices like the rest
UPDATE products SET pokemontcg_id = 'sv10.5b-106' WHERE pokemontcg_id IS NULL AND name = 'Tirtouga' AND card_set = 'Black Bolt' AND card_number = '106/086';
UPDATE products SET pokemontcg_id = 'me04-094' WHERE pokemontcg_id IS NULL AND name = 'Metang' AND card_set = 'Chaos Rising' AND card_number = '94';
UPDATE products SET pokemontcg_id = 'me04-107' WHERE pokemontcg_id IS NULL AND name = 'Emma' AND card_set = 'Chaos Rising' AND card_number = '107';
UPDATE products SET pokemontcg_id = 'me04-090' WHERE pokemontcg_id IS NULL AND name = 'Ampharos' AND card_set = 'Chaos Rising' AND card_number = '90';
UPDATE products SET pokemontcg_id = 'smp-SM60' WHERE pokemontcg_id IS NULL AND name = 'Charizard GX' AND card_set = 'SM Black Star Promo' AND card_number = 'SM60';
UPDATE products SET pokemontcg_id = 'xyp-XY121' WHERE pokemontcg_id IS NULL AND name = 'Charizard EX' AND card_set = 'XY Black Star Promo' AND card_number = 'XY121';
UPDATE products SET pokemontcg_id = 'sv10.5w-143' WHERE pokemontcg_id IS NULL AND name = 'Zoroark' AND card_set = 'White Flare' AND card_number = '143/086';
UPDATE products SET pokemontcg_id = 'mep-023' WHERE pokemontcg_id IS NULL AND name = 'Mega Charizard X EX' AND card_set = 'Mega Evolution Black Star Promo' AND card_number = '23';
UPDATE products SET pokemontcg_id = 'me02-109' WHERE pokemontcg_id IS NULL AND name = 'Mega Charizard X EX' AND card_set = 'Phantasmal Flames' AND card_number = '109/094';
UPDATE products SET pokemontcg_id = 'swsh10.5-079' WHERE pokemontcg_id IS NULL AND name = 'Mewtwo VSTAR' AND card_set = 'Pokemon GO' AND card_number = '079/078';
UPDATE products SET pokemontcg_id = 'me02.5-271' WHERE pokemontcg_id IS NULL AND name = 'Mega Dragonite EX' AND card_set = 'Ascended Heroes' AND card_number = '271/217';
UPDATE products SET pokemontcg_id = 'me03-116' WHERE pokemontcg_id IS NULL AND name = 'Tarragon' AND card_set = 'Perfect Order' AND card_number = '116/088';
UPDATE products SET pokemontcg_id = 'g1-RC29' WHERE pokemontcg_id IS NULL AND name = 'Pikachu' AND card_set = 'Generations: Radiant Collection' AND card_number = 'RC29/RC32';
UPDATE products SET pokemontcg_id = 'swsh4.5-73' WHERE pokemontcg_id IS NULL AND name = 'Alcremie VMAX' AND card_set = 'Shining Fates' AND card_number = '73';
UPDATE products SET pokemontcg_id = 'me02-098' WHERE pokemontcg_id IS NULL AND name = 'Piplup' AND card_set = 'Phantasmal Flames' AND card_number = '98';
UPDATE products SET pokemontcg_id = 'xy2-108' WHERE pokemontcg_id IS NULL AND name = 'Mega Charizard EX' AND card_set = 'Flashfire' AND card_number = '108/106';
UPDATE products SET pokemontcg_id = 'me02-100' WHERE pokemontcg_id IS NULL AND name = 'Zacian' AND card_set = 'Phantasmal Flames' AND card_number = '100';
UPDATE products SET pokemontcg_id = 'me02.5-225' WHERE pokemontcg_id IS NULL AND name = 'Scorbunny' AND card_set = 'Ascended Heroes' AND card_number = '225';
