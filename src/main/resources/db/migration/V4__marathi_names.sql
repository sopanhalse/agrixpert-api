-- Marathi names for the seeded crops and specializations. Like the seed lists, these are
-- placeholders pending expert review (spec section 11).
update crops set names = names || jsonb_build_object('mr', seed.mr), updated_at = now()
from (values
    ('COTTON',      'कापूस'),
    ('SOYBEAN',     'सोयाबीन'),
    ('WHEAT',       'गहू'),
    ('PADDY',       'भात (धान)'),
    ('MAIZE',       'मका'),
    ('JOWAR',       'ज्वारी'),
    ('BAJRA',       'बाजरी'),
    ('TUR',         'तूर'),
    ('GRAM',        'हरभरा'),
    ('MOONG',       'मूग'),
    ('URAD',        'उडीद'),
    ('GROUNDNUT',   'भुईमूग'),
    ('MUSTARD',     'मोहरी'),
    ('SUGARCANE',   'ऊस'),
    ('ONION',       'कांदा'),
    ('TOMATO',      'टोमॅटो'),
    ('POTATO',      'बटाटा'),
    ('CHILLI',      'मिरची'),
    ('BRINJAL',     'वांगी'),
    ('CAULIFLOWER', 'फुलकोबी'),
    ('GRAPES',      'द्राक्षे'),
    ('POMEGRANATE', 'डाळिंब'),
    ('BANANA',      'केळी'),
    ('MANGO',       'आंबा'),
    ('ORANGE',      'संत्री'),
    ('TURMERIC',    'हळद'),
    ('OTHER',       'इतर')
) as seed(code, mr)
where crops.code = seed.code;

update specializations set names = names || jsonb_build_object('mr', seed.mr), updated_at = now()
from (values
    ('PLANT_PATHOLOGY', 'पिकांचे रोग'),
    ('ENTOMOLOGY',      'कीड'),
    ('SOIL_SCIENCE',    'माती आणि पोषण'),
    ('AGRONOMY',        'पीक व्यवस्थापन'),
    ('HORTICULTURE',    'फळे आणि भाजीपाला'),
    ('WATER_MANAGEMENT','सिंचन आणि पाणी व्यवस्थापन'),
    ('WEED_SCIENCE',    'तण व्यवस्थापन'),
    ('SEED_SCIENCE',    'बियाणे आणि वाण'),
    ('ORGANIC_FARMING', 'सेंद्रिय आणि नैसर्गिक शेती'),
    ('POST_HARVEST',    'काढणीपश्चात व्यवस्थापन आणि साठवण'),
    ('FARM_MACHINERY',  'कृषी यंत्रे')
) as seed(code, mr)
where specializations.code = seed.code;
