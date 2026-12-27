-- Catalog details that disagreed with the official card. Each change matches the old value, so nothing else is
-- touched and a row already corrected is left alone.

-- Names: the same card was listed under different names
UPDATE products SET name = 'Mega Charizard X EX' WHERE name = 'Mega Charizard EX' AND card_set = 'Universal Promo Card' AND card_number = '23';
UPDATE products SET name = 'Mega Charizard X EX' WHERE name = 'Mega Charizard EX' AND card_set = 'Phantasmal Flames' AND card_number = '109/094';
UPDATE products SET name = 'Mew ex' WHERE name = 'Mew EX' AND card_set = 'Scarlet & Violet 151 (Promo)';

-- Sets
UPDATE products SET card_set = 'Lost Origin' WHERE card_set = 'Lost Origins';
UPDATE products SET card_set = 'Mega Evolution Black Star Promo' WHERE card_set = 'Universal Promo Card' AND pokemontcg_id = 'mep-023';
UPDATE products SET card_set = 'Mega Evolution Black Star Promo' WHERE card_set = 'Universal Promo Card' AND name = 'Mega Charizard X EX';
UPDATE products SET card_set = 'Burning Shadows' WHERE pokemontcg_id = 'sm3-80' AND card_set = 'Sun and Moon Base Set';
UPDATE products SET name = 'Team Magma''s Groudon EX', card_set = 'Double Crisis' WHERE pokemontcg_id = 'dc1-15' AND card_set = 'Team Magma''s';
UPDATE products SET card_set = 'XY Black Star Promo' WHERE pokemontcg_id = 'xyp-XY123' AND card_set = 'Promo';
UPDATE products SET name = 'Radiant Eevee', card_set = 'SWSH Black Star Promo' WHERE pokemontcg_id = 'swshp-SWSH230' AND card_set = 'Pokemon GO';

-- Card numbers, from the linked card
UPDATE products SET card_number = '53' WHERE pokemontcg_id = 'svp-053' AND (card_number = 'SV052' OR card_number IS NULL);
UPDATE products SET card_number = '86' WHERE pokemontcg_id = 'hgss3-86' AND card_number IS NULL;
UPDATE products SET card_number = '109' WHERE pokemontcg_id = 'xy12-109' AND card_number IS NULL;
UPDATE products SET card_number = '80' WHERE pokemontcg_id = 'sm3-80' AND card_number IS NULL;
UPDATE products SET card_number = '15' WHERE pokemontcg_id = 'dc1-15' AND card_number IS NULL;
UPDATE products SET card_number = 'XY123' WHERE pokemontcg_id = 'xyp-XY123' AND card_number IS NULL;
UPDATE products SET card_number = '94' WHERE pokemontcg_id = 'me03-094' AND card_number IS NULL;
UPDATE products SET card_number = '105' WHERE pokemontcg_id = 'me02-105' AND card_number IS NULL;
UPDATE products SET card_number = 'SWSH230' WHERE pokemontcg_id = 'swshp-SWSH230' AND card_number IS NULL;
