-- M3 part 1: problem reporting and the rule-based expert-type suggestion (spec 3.4, 3.5).
-- The categories come from the spec. The questions, the category-to-specialization rules and the
-- Hindi and Marathi wording are drafts pending review by agronomists (spec section 11).

create table problem_categories (
    id          uuid primary key,
    code        varchar(40) not null unique,
    names       jsonb       not null,
    sort_order  integer     not null default 0,
    active      boolean     not null default true,
    created_at  timestamptz not null,
    updated_at  timestamptz not null
);

-- Short one-tap questions. options: [{"code": "...", "names": {"en": "...", "hi": "...", "mr": "..."}}].
-- Answers are stored by code, so retire a question or option (active = false, or unlink it from its
-- category) instead of deleting it.
create table problem_questions (
    id          uuid primary key,
    code        varchar(40) not null unique,
    names       jsonb       not null,
    options     jsonb       not null,
    created_at  timestamptz not null,
    updated_at  timestamptz not null
);

create table problem_category_questions (
    category_id  uuid    not null references problem_categories (id),
    question_id  uuid    not null references problem_questions (id),
    sort_order   integer not null,
    primary key (category_id, question_id)
);

-- Rules: the best match first (lowest priority number). Rows with a crop replace the general rows of
-- that category for that crop. A category without rows falls back to AGRONOMY.
create table category_specialization_map (
    id                 uuid primary key,
    category_id        uuid        not null references problem_categories (id),
    crop_id            uuid references crops (id),
    specialization_id  uuid        not null references specializations (id),
    priority           integer     not null default 1,
    created_at         timestamptz not null,
    updated_at         timestamptz not null,
    unique nulls not distinct (category_id, crop_id, specialization_id)
);

create table problems (
    id                           uuid primary key,
    reported_by                  uuid        not null references users (id),
    farm_id                      uuid        not null references farms (id),
    cycle_id                     uuid        not null references crop_cycles (id),
    -- The crop when the problem was reported; the cycle can be corrected later.
    crop_id                      uuid        not null references crops (id),
    category_id                  uuid        not null references problem_categories (id),
    description                  text,
    answers                      jsonb       not null default '{}',
    -- Null if the farmer did not allow suggestions (consent EXPERT_TYPE_SUGGESTION).
    suggested_specialization_id  uuid references specializations (id),
    created_at                   timestamptz not null,
    updated_at                   timestamptz not null
);
create index problems_reported_by_idx on problems (reported_by, created_at desc);
create index problems_cycle_idx on problems (cycle_id, created_at desc);

create table problem_media (
    id          uuid primary key,
    problem_id  uuid        not null references problems (id),
    media_id    uuid        not null unique references media_objects (id),
    type        varchar(20) not null check (type in ('PHOTO')),
    sort_order  integer     not null,
    created_at  timestamptz not null,
    updated_at  timestamptz not null
);
create index problem_media_problem_idx on problem_media (problem_id, sort_order);

insert into problem_categories (id, code, names, sort_order, created_at, updated_at)
select gen_random_uuid(), code, jsonb_build_object('en', en, 'hi', hi, 'mr', mr), ord, now(), now()
from (values
    ('DISEASE',             'Disease',             'रोग',               'रोग',                 10),
    ('PEST',                'Pest',                'कीट',               'कीड',                 20),
    ('NUTRIENT_DEFICIENCY', 'Nutrient deficiency', 'पोषक तत्वों की कमी',   'अन्नद्रव्यांची कमतरता',    30),
    ('IRRIGATION',          'Irrigation',          'सिंचाई',             'सिंचन',               40),
    ('SOIL',                'Soil',                'मिट्टी',              'माती',                50),
    ('WEATHER',             'Weather',             'मौसम',              'हवामान',              60),
    ('GROWTH',              'Growth',              'बढ़वार',             'वाढ',                 70),
    ('FLOWERING',           'Flowering',           'फूल आना',           'फुलोरा',              80),
    ('FRUIT_DEVELOPMENT',   'Fruit development',   'फल का विकास',        'फळांची वाढ',           90),
    ('WEED',                'Weeds',               'खरपतवार',           'तण',                 100),
    ('HARVEST',             'Harvest',             'कटाई',              'काढणी',              110),
    ('POST_HARVEST',        'After harvest',       'कटाई के बाद',        'काढणीनंतर',           120),
    ('MACHINERY',           'Machinery',           'कृषि यंत्र',          'कृषी यंत्रे',            130),
    ('OTHER',               'Other',               'अन्य',              'इतर',                999)
) as seed(code, en, hi, mr, ord);

with option_seed(question, ord, code, en, hi, mr) as (values
    ('SINCE', 1, 'TODAY_YESTERDAY', 'Today or yesterday', 'आज या कल', 'आज किंवा काल'),
    ('SINCE', 2, 'THIS_WEEK', 'In the last week', 'पिछले एक हफ्ते में', 'गेल्या आठवड्यात'),
    ('SINCE', 3, 'OVER_A_WEEK', 'More than a week ago', 'एक हफ्ते से पहले', 'एका आठवड्यापूर्वी'),
    ('SPREAD', 1, 'FEW_PLANTS', 'A few plants', 'कुछ पौधे', 'काही झाडे'),
    ('SPREAD', 2, 'PATCHES', 'Some patches', 'कुछ हिस्से', 'काही भाग'),
    ('SPREAD', 3, 'HALF', 'About half', 'लगभग आधा', 'सुमारे अर्धे'),
    ('SPREAD', 4, 'WHOLE_FIELD', 'The whole field', 'पूरा खेत', 'संपूर्ण शेत'),
    ('PLANT_PART', 1, 'LEAVES', 'Leaves', 'पत्तियाँ', 'पाने'),
    ('PLANT_PART', 2, 'STEM', 'Stem', 'तना', 'खोड'),
    ('PLANT_PART', 3, 'ROOTS', 'Roots', 'जड़ें', 'मुळे'),
    ('PLANT_PART', 4, 'FLOWERS', 'Flowers', 'फूल', 'फुले'),
    ('PLANT_PART', 5, 'FRUIT_GRAIN', 'Fruit or grain', 'फल या दाना', 'फळ किंवा दाणा'),
    ('DISEASE_SIGN', 1, 'SPOTS', 'Spots', 'धब्बे', 'ठिपके'),
    ('DISEASE_SIGN', 2, 'WILTING', 'Wilting', 'मुरझाना', 'कोमेजणे'),
    ('DISEASE_SIGN', 3, 'ROT', 'Rotting', 'सड़न', 'कुजणे'),
    ('DISEASE_SIGN', 4, 'POWDER', 'White powder or mould', 'सफेद पाउडर या फफूंद', 'पांढरी भुकटी किंवा बुरशी'),
    ('DISEASE_SIGN', 5, 'CURLING', 'Curled leaves', 'मुड़ी हुई पत्तियाँ', 'वळलेली पाने'),
    ('DISEASE_SIGN', 6, 'OTHER', 'Something else', 'कुछ और', 'इतर काही'),
    ('PEST_SEEN', 1, 'CATERPILLARS', 'Worms or caterpillars', 'इल्ली या सुंडी', 'अळी'),
    ('PEST_SEEN', 2, 'SMALL_INSECTS', 'Small insects on the plant', 'पौधे पर छोटे कीड़े', 'झाडावर छोटे किडे'),
    ('PEST_SEEN', 3, 'ANIMALS', 'Rats, birds or animals', 'चूहे, पक्षी या जानवर', 'उंदीर, पक्षी किंवा प्राणी'),
    ('PEST_SEEN', 4, 'ONLY_DAMAGE', 'Only the damage', 'सिर्फ नुकसान दिखता है', 'फक्त नुकसान दिसते'),
    ('LEAF_COLOUR', 1, 'YELLOW', 'Yellow', 'पीली', 'पिवळी'),
    ('LEAF_COLOUR', 2, 'PURPLE_RED', 'Purple or red', 'बैंगनी या लाल', 'जांभळी किंवा लाल'),
    ('LEAF_COLOUR', 3, 'BROWN_EDGES', 'Brown edges', 'किनारे भूरे', 'कडा तपकिरी'),
    ('LEAF_COLOUR', 4, 'PALE', 'Pale green', 'हल्की हरी', 'फिकट हिरवी'),
    ('LEAF_COLOUR', 5, 'NORMAL', 'Normal', 'सामान्य', 'नेहमीसारखी'),
    ('LAST_FERTILIZER', 1, 'WITHIN_WEEK', 'In the last week', 'पिछले एक हफ्ते में', 'गेल्या आठवड्यात'),
    ('LAST_FERTILIZER', 2, 'WITHIN_MONTH', 'In the last month', 'पिछले एक महीने में', 'गेल्या महिन्यात'),
    ('LAST_FERTILIZER', 3, 'OVER_A_MONTH', 'More than a month ago', 'एक महीने से पहले', 'एका महिन्यापूर्वी'),
    ('LAST_FERTILIZER', 4, 'NOT_GIVEN', 'Not given', 'नहीं दी', 'दिले नाही'),
    ('WATER_ISSUE', 1, 'TOO_LITTLE', 'Too little water', 'पानी कम है', 'पाणी कमी आहे'),
    ('WATER_ISSUE', 2, 'TOO_MUCH', 'Too much water', 'पानी ज़्यादा है', 'पाणी जास्त आहे'),
    ('WATER_ISSUE', 3, 'EQUIPMENT', 'Pump, pipe or drip problem', 'पंप, पाइप या ड्रिप की समस्या', 'पंप, पाइप किंवा ठिबकची अडचण'),
    ('WATER_ISSUE', 4, 'SALTY', 'Salty or bad water', 'खारा या खराब पानी', 'खारे किंवा खराब पाणी'),
    ('LAST_WATERED', 1, 'TODAY_YESTERDAY', 'Today or yesterday', 'आज या कल', 'आज किंवा काल'),
    ('LAST_WATERED', 2, 'THIS_WEEK', 'In the last week', 'पिछले एक हफ्ते में', 'गेल्या आठवड्यात'),
    ('LAST_WATERED', 3, 'OVER_A_WEEK', 'More than a week ago', 'एक हफ्ते से पहले', 'एका आठवड्यापूर्वी'),
    ('SOIL_ISSUE', 1, 'HARD', 'Hard soil', 'सख्त मिट्टी', 'कडक माती'),
    ('SOIL_ISSUE', 2, 'WATERLOGGED', 'Water stands in the field', 'खेत में पानी भरता है', 'शेतात पाणी साचते'),
    ('SOIL_ISSUE', 3, 'WHITE_LAYER', 'White layer on top', 'ऊपर सफेद परत', 'वर पांढरा थर'),
    ('SOIL_ISSUE', 4, 'EROSION', 'Soil is washing away', 'मिट्टी बह रही है', 'माती वाहून जाते'),
    ('SOIL_ISSUE', 5, 'NOT_SURE', 'Not sure', 'पता नहीं', 'माहीत नाही'),
    ('SOIL_TESTED', 1, 'YES', 'Yes', 'हाँ', 'हो'),
    ('SOIL_TESTED', 2, 'NO', 'No', 'नहीं', 'नाही'),
    ('WEATHER_EVENT', 1, 'HEAVY_RAIN', 'Heavy rain or flood', 'तेज़ बारिश या बाढ़', 'जोरदार पाऊस किंवा पूर'),
    ('WEATHER_EVENT', 2, 'HAIL', 'Hail', 'ओले', 'गारपीट'),
    ('WEATHER_EVENT', 3, 'WIND', 'Strong wind', 'तेज़ हवा', 'जोरदार वारा'),
    ('WEATHER_EVENT', 4, 'HEAT', 'Heat', 'तेज़ गर्मी', 'कडक उष्णता'),
    ('WEATHER_EVENT', 5, 'COLD', 'Cold or frost', 'ठंड या पाला', 'थंडी किंवा दव गोठणे'),
    ('WEATHER_EVENT', 6, 'NO_RAIN', 'No rain', 'बारिश नहीं हुई', 'पाऊस नाही'),
    ('GROWTH_SIGN', 1, 'NOT_SPROUTING', 'Seeds did not sprout well', 'बीज ठीक से नहीं उगे', 'बियाणे नीट उगवले नाही'),
    ('GROWTH_SIGN', 2, 'SHORT', 'Plants are too small', 'पौधे छोटे रह गए', 'झाडे लहान राहिली'),
    ('GROWTH_SIGN', 3, 'UNEVEN', 'Uneven growth', 'बढ़वार एक जैसी नहीं', 'वाढ एकसारखी नाही'),
    ('GROWTH_SIGN', 4, 'FALLING', 'Plants are falling over', 'पौधे गिर रहे हैं', 'झाडे आडवी पडत आहेत'),
    ('FLOWER_SIGN', 1, 'FEW', 'Few or no flowers', 'फूल कम हैं या नहीं हैं', 'फुले कमी आहेत किंवा नाहीत'),
    ('FLOWER_SIGN', 2, 'DROPPING', 'Flowers are falling', 'फूल झड़ रहे हैं', 'फुले गळत आहेत'),
    ('FLOWER_SIGN', 3, 'LATE', 'Flowers are late', 'फूल देर से आए', 'फुले उशिरा आली'),
    ('FRUIT_SIGN', 1, 'SMALL', 'Small fruit', 'फल छोटे हैं', 'फळे लहान आहेत'),
    ('FRUIT_SIGN', 2, 'DROPPING', 'Fruit is falling', 'फल झड़ रहे हैं', 'फळे गळत आहेत'),
    ('FRUIT_SIGN', 3, 'CRACKED', 'Fruit is cracking', 'फल फट रहे हैं', 'फळे तडकत आहेत'),
    ('FRUIT_SIGN', 4, 'BAD_SHAPE', 'Bad shape or colour', 'आकार या रंग खराब', 'आकार किंवा रंग खराब'),
    ('WEED_TYPE', 1, 'GRASS', 'Like grass', 'घास जैसी', 'गवतासारखे'),
    ('WEED_TYPE', 2, 'BROAD_LEAF', 'Wide leaves', 'चौड़ी पत्ती', 'रुंद पाने'),
    ('WEED_TYPE', 3, 'CREEPER', 'Climbing or creeping', 'बेल जैसी', 'वेलीसारखे'),
    ('WEED_TYPE', 4, 'NOT_SURE', 'Not sure', 'पता नहीं', 'माहीत नाही'),
    ('WEED_HEIGHT', 1, 'SHORTER', 'Shorter than the crop', 'फसल से छोटी', 'पिकापेक्षा लहान'),
    ('WEED_HEIGHT', 2, 'SAME', 'Same as the crop', 'फसल के बराबर', 'पिकाएवढे'),
    ('WEED_HEIGHT', 3, 'TALLER', 'Taller than the crop', 'फसल से ऊँची', 'पिकापेक्षा उंच'),
    ('HARVEST_ISSUE', 1, 'WHEN', 'When to harvest', 'कटाई कब करें', 'काढणी केव्हा करावी'),
    ('HARVEST_ISSUE', 2, 'LOW_YIELD', 'Low yield', 'पैदावार कम', 'उत्पादन कमी'),
    ('HARVEST_ISSUE', 3, 'QUALITY', 'Poor quality', 'गुणवत्ता खराब', 'गुणवत्ता खराब'),
    ('HARVEST_ISSUE', 4, 'LOSSES', 'Losses while harvesting', 'कटाई में नुकसान', 'काढणीत नुकसान'),
    ('HARVEST_TIME', 1, 'READY', 'Ready now', 'अभी तैयार है', 'आता तयार आहे'),
    ('HARVEST_TIME', 2, 'SOON', 'In the next few weeks', 'कुछ हफ्तों में', 'काही आठवड्यांत'),
    ('HARVEST_TIME', 3, 'STARTED', 'Harvest has started', 'कटाई शुरू हो गई', 'काढणी सुरू झाली'),
    ('STORAGE_ISSUE', 1, 'ROTTING', 'Rotting or mould', 'सड़न या फफूंद', 'कुजणे किंवा बुरशी'),
    ('STORAGE_ISSUE', 2, 'INSECTS', 'Insects or rats', 'कीड़े या चूहे', 'किडे किंवा उंदीर'),
    ('STORAGE_ISSUE', 3, 'DRYING', 'Drying', 'सुखाना', 'वाळवणे'),
    ('STORAGE_ISSUE', 4, 'WHERE', 'How or where to store', 'कैसे या कहाँ रखें', 'कसे किंवा कुठे साठवावे'),
    ('SINCE_HARVEST', 1, 'THIS_WEEK', 'In the last week', 'पिछले एक हफ्ते में', 'गेल्या आठवड्यात'),
    ('SINCE_HARVEST', 2, 'THIS_MONTH', 'In the last month', 'पिछले एक महीने में', 'गेल्या महिन्यात'),
    ('SINCE_HARVEST', 3, 'LONGER', 'More than a month ago', 'एक महीने से पहले', 'एका महिन्यापूर्वी'),
    ('MACHINE_TYPE', 1, 'TRACTOR', 'Tractor', 'ट्रैक्टर', 'ट्रॅक्टर'),
    ('MACHINE_TYPE', 2, 'PUMP', 'Water pump', 'पानी का पंप', 'पाण्याचा पंप'),
    ('MACHINE_TYPE', 3, 'SPRAYER', 'Sprayer', 'स्प्रेयर', 'फवारणी यंत्र'),
    ('MACHINE_TYPE', 4, 'HARVESTER', 'Harvester or thresher', 'हार्वेस्टर या थ्रेशर', 'हार्वेस्टर किंवा मळणी यंत्र'),
    ('MACHINE_TYPE', 5, 'OTHER', 'Another machine', 'दूसरा यंत्र', 'दुसरे यंत्र'),
    ('MACHINE_ISSUE', 1, 'NOT_STARTING', 'It does not start', 'चालू नहीं होता', 'सुरू होत नाही'),
    ('MACHINE_ISSUE', 2, 'WORKS_BADLY', 'It works badly', 'ठीक से काम नहीं करता', 'नीट काम करत नाही'),
    ('MACHINE_ISSUE', 3, 'BROKEN', 'A part is broken', 'कोई पुर्ज़ा टूटा है', 'एखादा भाग तुटला आहे'),
    ('MACHINE_ISSUE', 4, 'HOW_TO_USE', 'How to use it', 'इस्तेमाल कैसे करें', 'कसे वापरावे')
)
insert into problem_questions (id, code, names, options, created_at, updated_at)
select gen_random_uuid(), q.code, jsonb_build_object('en', q.en, 'hi', q.hi, 'mr', q.mr),
       (select jsonb_agg(jsonb_build_object('code', o.code, 'names',
                                            jsonb_build_object('en', o.en, 'hi', o.hi, 'mr', o.mr)) order by o.ord)
        from option_seed o where o.question = q.code), now(), now()
from (values
    ('SINCE',           'When did it start?',                       'यह कब शुरू हुआ?',                  'हे कधी सुरू झाले?'),
    ('SPREAD',          'How much of the field is affected?',       'खेत का कितना हिस्सा प्रभावित है?',        'शेताचा किती भाग बाधित आहे?'),
    ('PLANT_PART',      'Which part of the plant?',                 'पौधे का कौन सा हिस्सा?',              'झाडाचा कोणता भाग?'),
    ('DISEASE_SIGN',    'What do you see?',                         'क्या दिख रहा है?',                   'काय दिसते?'),
    ('PEST_SEEN',       'What did you see?',                        'आपने क्या देखा?',                    'तुम्हाला काय दिसले?'),
    ('LEAF_COLOUR',     'What colour are the leaves?',              'पत्तियों का रंग कैसा है?',              'पानांचा रंग कसा आहे?'),
    ('LAST_FERTILIZER', 'When did you last give fertilizer?',       'आखिरी बार खाद कब दी?',              'शेवटचे खत कधी दिले?'),
    ('WATER_ISSUE',     'What is the water problem?',               'पानी की क्या समस्या है?',               'पाण्याची काय समस्या आहे?'),
    ('LAST_WATERED',    'When did you last water the field?',       'आखिरी बार पानी कब दिया?',            'शेवटचे पाणी कधी दिले?'),
    ('SOIL_ISSUE',      'What is the soil problem?',                'मिट्टी की क्या समस्या है?',              'मातीची काय समस्या आहे?'),
    ('SOIL_TESTED',     'Was the soil tested in the last 2 years?', 'क्या पिछले 2 साल में मिट्टी की जाँच हुई?',   'गेल्या 2 वर्षांत माती परीक्षण झाले का?'),
    ('WEATHER_EVENT',   'What happened?',                           'क्या हुआ?',                        'काय झाले?'),
    ('GROWTH_SIGN',     'What is wrong with the growth?',           'बढ़वार में क्या समस्या है?',             'वाढीत काय समस्या आहे?'),
    ('FLOWER_SIGN',     'What is wrong with the flowers?',          'फूलों में क्या समस्या है?',              'फुलांमध्ये काय समस्या आहे?'),
    ('FRUIT_SIGN',      'What is wrong with the fruit?',            'फलों में क्या समस्या है?',               'फळांमध्ये काय समस्या आहे?'),
    ('WEED_TYPE',       'What do the weeds look like?',             'खरपतवार कैसी दिखती है?',             'तण कसे दिसते?'),
    ('WEED_HEIGHT',     'How tall are the weeds?',                  'खरपतवार कितनी ऊँची है?',             'तण किती उंच आहे?'),
    ('HARVEST_ISSUE',   'What do you need help with?',              'आपको किसमें मदद चाहिए?',             'तुम्हाला कशात मदत हवी आहे?'),
    ('HARVEST_TIME',    'When is the harvest?',                     'कटाई कब है?',                      'काढणी कधी आहे?'),
    ('STORAGE_ISSUE',   'What do you need help with?',              'आपको किसमें मदद चाहिए?',             'तुम्हाला कशात मदत हवी आहे?'),
    ('SINCE_HARVEST',   'When did you harvest?',                    'कटाई कब की?',                      'काढणी कधी केली?'),
    ('MACHINE_TYPE',    'Which machine?',                           'कौन सा यंत्र?',                      'कोणते यंत्र?'),
    ('MACHINE_ISSUE',   'What is the problem?',                     'क्या समस्या है?',                    'काय समस्या आहे?')
) as q(code, en, hi, mr);

insert into problem_category_questions (category_id, question_id, sort_order)
select c.id, q.id, link.ord
from (values
    ('DISEASE', 'DISEASE_SIGN', 1), ('DISEASE', 'PLANT_PART', 2), ('DISEASE', 'SPREAD', 3), ('DISEASE', 'SINCE', 4),
    ('PEST', 'PEST_SEEN', 1), ('PEST', 'PLANT_PART', 2), ('PEST', 'SPREAD', 3), ('PEST', 'SINCE', 4),
    ('NUTRIENT_DEFICIENCY', 'LEAF_COLOUR', 1), ('NUTRIENT_DEFICIENCY', 'SPREAD', 2),
    ('NUTRIENT_DEFICIENCY', 'LAST_FERTILIZER', 3),
    ('IRRIGATION', 'WATER_ISSUE', 1), ('IRRIGATION', 'LAST_WATERED', 2), ('IRRIGATION', 'SPREAD', 3),
    ('SOIL', 'SOIL_ISSUE', 1), ('SOIL', 'SPREAD', 2), ('SOIL', 'SOIL_TESTED', 3),
    ('WEATHER', 'WEATHER_EVENT', 1), ('WEATHER', 'SPREAD', 2), ('WEATHER', 'SINCE', 3),
    ('GROWTH', 'GROWTH_SIGN', 1), ('GROWTH', 'SPREAD', 2), ('GROWTH', 'SINCE', 3),
    ('FLOWERING', 'FLOWER_SIGN', 1), ('FLOWERING', 'SPREAD', 2), ('FLOWERING', 'SINCE', 3),
    ('FRUIT_DEVELOPMENT', 'FRUIT_SIGN', 1), ('FRUIT_DEVELOPMENT', 'SPREAD', 2), ('FRUIT_DEVELOPMENT', 'SINCE', 3),
    ('WEED', 'WEED_TYPE', 1), ('WEED', 'WEED_HEIGHT', 2), ('WEED', 'SPREAD', 3),
    ('HARVEST', 'HARVEST_ISSUE', 1), ('HARVEST', 'HARVEST_TIME', 2),
    ('POST_HARVEST', 'STORAGE_ISSUE', 1), ('POST_HARVEST', 'SINCE_HARVEST', 2),
    ('MACHINERY', 'MACHINE_TYPE', 1), ('MACHINERY', 'MACHINE_ISSUE', 2),
    ('OTHER', 'SPREAD', 1), ('OTHER', 'SINCE', 2)
) as link(category, question, ord)
join problem_categories c on c.code = link.category
join problem_questions q on q.code = link.question;

-- General rules. OTHER has none on purpose: it uses the fallback.
insert into category_specialization_map (id, category_id, crop_id, specialization_id, priority, created_at, updated_at)
select gen_random_uuid(), c.id, null, s.id, rule.priority, now(), now()
from (values
    ('DISEASE',             'PLANT_PATHOLOGY',  1),
    ('PEST',                'ENTOMOLOGY',       1),
    ('NUTRIENT_DEFICIENCY', 'SOIL_SCIENCE',     1),
    ('NUTRIENT_DEFICIENCY', 'AGRONOMY',         2),
    ('IRRIGATION',          'WATER_MANAGEMENT', 1),
    ('SOIL',                'SOIL_SCIENCE',     1),
    ('WEATHER',             'AGRONOMY',         1),
    ('GROWTH',              'AGRONOMY',         1),
    ('GROWTH',              'SEED_SCIENCE',     2),
    ('FLOWERING',           'AGRONOMY',         1),
    ('FRUIT_DEVELOPMENT',   'AGRONOMY',         1),
    ('WEED',                'WEED_SCIENCE',     1),
    ('WEED',                'AGRONOMY',         2),
    ('HARVEST',             'AGRONOMY',         1),
    ('POST_HARVEST',        'POST_HARVEST',     1),
    ('MACHINERY',           'FARM_MACHINERY',   1)
) as rule(category, specialization, priority)
join problem_categories c on c.code = rule.category
join specializations s on s.code = rule.specialization;

-- Fruit and vegetable crops: growth, flowering and fruit problems go to a horticulture expert first.
insert into category_specialization_map (id, category_id, crop_id, specialization_id, priority, created_at, updated_at)
select gen_random_uuid(), c.id, crop.id, s.id, rule.priority, now(), now()
from (values ('HORTICULTURE', 1), ('AGRONOMY', 2)) as rule(specialization, priority)
join specializations s on s.code = rule.specialization
cross join (select id from problem_categories where code in ('GROWTH', 'FLOWERING', 'FRUIT_DEVELOPMENT')) c
cross join (select id from crops where category in ('FRUIT', 'VEGETABLE')) crop;
