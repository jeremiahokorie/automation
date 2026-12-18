-- Business categories and location: SQL queries (MySQL 8)
--
-- None of these is required: when the backend starts, Hibernate adds the new columns and
-- BusinessCategoryInitializer adds the 15 default categories if no category has a name yet.
-- Run them only to prepare a database by hand, or to add categories that are missing.
--
-- Order: 1. business category table, 2. default categories, 3. business registration columns.
-- Step 3 needs business_type, local_governments and wards to exist.
-- Before running on the live database, take a backup and run the check queries (step 4) first.
-- The ALTER TABLE statements fail harmlessly with "Duplicate column name" if the column is already
-- there, because MySQL 8 has no ADD COLUMN IF NOT EXISTS. Run them one at a time.


-- ---------------------------------------------------------------------------------------------
-- 1. Business category table
-- ---------------------------------------------------------------------------------------------

-- business_type already exists (migration V1__init_tables.sql). The only new column is active.
ALTER TABLE business_type ADD COLUMN active BIT(1) NULL;

-- The full table as the backend expects it, for a new database:
--   id          category id the form sends as businessTypeId
--   name        shown on the form and the permit; unique ignoring case, enforced by the backend
--   description helper text on the form
--   active      0 hides the category from the form; 1 or NULL shows it
CREATE TABLE IF NOT EXISTS business_type (
  id          BIGINT       NOT NULL AUTO_INCREMENT,
  name        VARCHAR(255) NULL,
  description VARCHAR(255) NULL,
  active      BIT(1)       NULL,   -- NULL counts as active
  PRIMARY KEY (id)
);


-- ---------------------------------------------------------------------------------------------
-- 2. Default categories
-- ---------------------------------------------------------------------------------------------

-- The 15 defaults the backend adds at startup. Skips names that already exist, ignoring case,
-- so it can be run more than once.
INSERT INTO business_type (name, description, active)
SELECT d.name, d.description, b'1'
FROM (
  SELECT 'Agriculture' AS name, 'Farming, fishing, livestock and agro-processing' AS description
  UNION ALL SELECT 'Construction',       'Building, civil works and related services'
  UNION ALL SELECT 'E-commerce',         'Selling goods or services online'
  UNION ALL SELECT 'Education',          'Schools, training and educational services'
  UNION ALL SELECT 'Entertainment',      'Events, media, music, film and sports'
  UNION ALL SELECT 'Financial Services', 'Banks, microfinance, insurance and investment firms'
  UNION ALL SELECT 'Healthcare',         'Clinics, pharmacies and medical services'
  UNION ALL SELECT 'Hospitality',        'Hotels, restaurants and other food and accommodation'
  UNION ALL SELECT 'Manufacturing',      'Producing goods from raw materials'
  UNION ALL SELECT 'Real Estate',        'Buying, selling, letting and managing property'
  UNION ALL SELECT 'Retail',             'Selling goods directly to consumers'
  UNION ALL SELECT 'Services',           'Professional, personal and other services'
  UNION ALL SELECT 'Technology',         'Software, hardware and IT services'
  UNION ALL SELECT 'Transportation',     'Moving goods or people, logistics'
  UNION ALL SELECT 'Utilities',          'Electricity, gas, water and waste'
) d
WHERE NOT EXISTS (SELECT 1 FROM business_type t WHERE LOWER(t.name) = LOWER(d.name));

-- Examples, commented out so running this file doesn't add or hide anything by accident.
-- Admins can do the same from the Business categories page (POST, PUT and DELETE /business/categories).

-- Add a single category:
-- INSERT INTO business_type (name, description, active)
-- VALUES ('Fashion', 'Clothing, tailoring and fashion design', b'1');

-- Hide a category from the form without deleting it (businesses already in it keep it):
-- UPDATE business_type SET active = b'0' WHERE name = 'Fashion';


-- ---------------------------------------------------------------------------------------------
-- 3. Business registration columns
-- ---------------------------------------------------------------------------------------------

-- Category, LGA and ward of each business. Nullable, so businesses registered earlier keep working.
--   business_type_id     BIGINT              -> business_type.id
--   local_government_id  VARCHAR(255), UUID  -> local_governments.id
--   ward_id              VARCHAR(255), UUID  -> wards.id (the backend checks the ward is in the LGA)
-- When Hibernate adds these itself, the foreign keys get generated names such as
-- FK7ked303k3coemj3ji2p9ptwus. If you create them here with readable names, Hibernate sees the
-- columns are already linked and adds nothing.
ALTER TABLE business_registration
  ADD COLUMN business_type_id    BIGINT       NULL,
  ADD COLUMN local_government_id VARCHAR(255) NULL,
  ADD COLUMN ward_id             VARCHAR(255) NULL,
  ADD CONSTRAINT fk_business_registration_business_type
    FOREIGN KEY (business_type_id)    REFERENCES business_type (id),
  ADD CONSTRAINT fk_business_registration_local_government
    FOREIGN KEY (local_government_id) REFERENCES local_governments (id),
  ADD CONSTRAINT fk_business_registration_ward
    FOREIGN KEY (ward_id)             REFERENCES wards (id);


-- ---------------------------------------------------------------------------------------------
-- 4. Check queries (read only; run before and after the changes)
-- ---------------------------------------------------------------------------------------------

-- Which categories exist (rows with no name are hidden from the form):
SELECT id, name, description, active FROM business_type ORDER BY name;

-- Whether the new columns are already there:
SHOW COLUMNS FROM business_type LIKE 'active';
SHOW COLUMNS FROM business_registration
  WHERE Field IN ('business_type_id', 'local_government_id', 'ward_id');

-- How many businesses use each category:
SELECT t.name, COUNT(b.id) AS businesses
FROM business_type t
LEFT JOIN business_registration b ON b.business_type_id = t.id
GROUP BY t.id, t.name
ORDER BY t.name;

-- Businesses with no location or category (those registered before this release):
SELECT id, business_number, business_name
FROM business_registration
WHERE local_government_id IS NULL OR ward_id IS NULL OR business_type_id IS NULL;

-- Businesses whose ward is not in their LGA (should return no rows):
SELECT b.id, b.business_number
FROM business_registration b
JOIN wards w ON w.id = b.ward_id
WHERE w.local_government_id <> b.local_government_id;
