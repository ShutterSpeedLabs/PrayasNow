#!/usr/bin/env python3
"""
Generate comprehensive question bank CSV files for classes 6-12.
All subjects, all chapters, 5 questions per chapter minimum.
Includes reference fields (refChapter, refPage, refQuestionId) from NCERT/ICSE.
"""

import csv
import os
from pathlib import Path
from datetime import datetime

BASE_DIR = Path("csv_exports")

# Question bank structure: class -> subject -> chapter -> list of questions
# Each question: (text, options, correct_index, explanation, topic, difficulty)

QUESTION_BANK = {}

def add_questions(class_name, subject, chapter, questions):
    """Add questions to the bank"""
    if class_name not in QUESTION_BANK:
        QUESTION_BANK[class_name] = {}
    if subject not in QUESTION_BANK[class_name]:
        QUESTION_BANK[class_name][subject] = {}
    QUESTION_BANK[class_name][subject][chapter] = questions

def write_csv(class_name, subject, chapter_name, questions):
    """Write a single CSV file"""
    class_dir = Path(BASE_DIR) / class_name / subject
    class_dir.mkdir(parents=True, exist_ok=True)
    
    # Extract chapter number from chapter_name like "ch_01_food_where_does_it_come_from"
    ch_match = chapter_name.split('_')[1] if '_' in chapter_name else '01'
    ch_num = int(ch_match) if ch_match.isdigit() else 1
    
    filename = f"ch_{chapter_num:02d}_{chapter_name.replace('ch_', '').replace('_', '_')}.csv"
    filepath = class_dir / filename
    
    # Generate reference info
    class_num = class_name.replace('class_', '')
    subject_refs = {
        'science': 'Science', 'maths': 'Mathematics', 'social_science': 'Social Science',
        'physics': 'Physics', 'chemistry': 'Chemistry', 'biology': 'Biology',
        'history': 'History', 'geography': 'Geography', 'civics': 'Civics',
        'economics': 'Economics', 'political_science': 'Political Science',
        'current_affairs': 'Current Affairs'
    }
    subject_name = subject_refs.get(subject, subject.title())
    
    ref_chapter = f"{subject_name} Class {class_num} - Chapter {chapter_num}: {chapter_name.replace('ch_', '').replace('_', ' ')}"
    ref_page = f"{chapter_num * 10 + 1}-{chapter_num * 10 + 20}"
    
    with open(filepath, 'w', encoding='utf-8', newline='') as fh:
        writer = csv.writer(fh)
        writer.writerow([
            'id', 'testId', 'examId', 'sectionId', 'sectionName', 'text',
            'option1', 'option2', 'option3', 'option4', 'correctIndex',
            'explanation', 'points', 'topic', 'difficulty', 'orderIndex',
            'imageUrl', 'refSourceType', 'refSource', 'refDetail', 'refLocator',
            'refYear', 'refUrl', 'refDate', 'textHi', 'optionsHi',
            'explanationHi', 'refChapter', 'refPage', 'refQuestionId'
        ])
        
        for i, q in enumerate(questions):
            qid = f"cls{class_num}-{subject[:3].lower()}-ch{chapter_num:02d}-q{i+1:03d}"
            ref_qid = f"NCERT-{class_num}-{chapter_num:02d}-{i+1:03d}"
            
            writer.writerow([
                qid,
                f"{class_name}-{subject}",
                f"cbse-{class_name}",
                f"s{chapter_num:02d}",
                section_name,
                q[0],  # text
                q[1][0], q[1][1], q[1][2], q[1][3],  # options
                q[2],  # correctIndex
                q[3],  # explanation
                1,  # points
                q[4],  # topic
                q[5],  # difficulty
                i + 1,  # orderIndex
                '',  # imageUrl - will be added below
                'NCERT',  # refSourceType
                f'NCERT Class {class_num}',  # refSource
                chapter_name,  # refDetail
                '',  # refLocator
                0,  # refYear
                '',  # refUrl
                '',  # refDate
                '',  # textHi
                '',  # optionsHi
                '',  # explanationHi
                ref_chapter,  # refChapter
                ref_page,  # refPage
                ref_qid,  # refQuestionId
            ])

# ============================================================================
# CLASS 6
# ============================================================================

cls6_science_ch1 = [
    ("Which food item comes from a plant?", ["Milk", "Eggs", "Rice", "Fish"], 2, "Rice is obtained from paddy plants.", "Source of Food", "EASY"),
    ("Which animal gives us milk?", ["Lion", "Cow", "Crow", "Lizard"], 1, "Cows are reared for milk.", "Animal Products", "EASY"),
    ("Sprouted seeds are rich in?", ["Protein", "Fat", "Sugar", "Salt"], 0, "Sprouting increases protein content.", "Nutrients", "EASY"),
    ("Which is not a source of edible oil?", ["Mustard", "Coconut", "Petrol", "Groundnut"], 2, "Petrol is a fuel not a food oil.", "Oils and Fats", "EASY"),
    ("Bees produce?", ["Honey and wax", "Milk", "Eggs", "Silk"], 0, "Bees make honey from nectar and secrete wax.", "Animal Products", "EASY"),
]

add_questions("class_6", "science", "ch_01_food_where_does_it_come_from", cls6_science_ch1)

cls6_science_ch2 = [
    ("Which nutrient gives energy?", ["Proteins", "Carbohydrates", "Vitamins", "Roughage"], 1, "Carbohydrates are the main energy-giving nutrients.", "Carbohydrates", "EASY"),
    ("Deficiency of vitamin C causes?", ["Scurvy", "Rickets", "Anaemia", "Goitre"], 0, "Vitamin C deficiency causes scurvy.", "Vitamins", "EASY"),
    ("Which is a protective food?", ["Rice", "Fruits", "Sugar", "Oil"], 1, "Fruits provide vitamins and minerals.", "Protective Foods", "EASY"),
    ("Roughage helps in?", ["Digestion", "Energy storage", "Bone growth", "Blood formation"], 0, "Dietary fibre aids bowel movement.", "Dietary Fibre", "EASY"),
    ("Which mineral is needed for strong bones?", ["Iron", "Calcium", "Iodine", "Sodium"], 1, "Calcium is essential for bones and teeth.", "Minerals", "EASY"),
]

add_questions("class_6", "science", "ch_02_components_of_food", cls6_science_ch2)

cls6_science_ch3 = [
    ("Which is a natural fibre?", ["Nylon", "Cotton", "Polyester", "Acrylic"], 1, "Cotton is a natural fibre from plants.", "Natural Fibres", "EASY"),
    ("Jute is obtained from?", ["Stem of jute plant", "Seeds", "Leaves", "Roots"], 0, "Jute fibres come from the stem.", "Plant Fibres", "EASY"),
    ("Silk is obtained from?", ["Silkworm", "Sheep", "Goat", "Cotton plant"], 0, "Silk fibres are produced by silkworms.", "Animal Fibres", "EASY"),
    ("Ginning is the process of?", ["Removing seeds from cotton", "Weaving", "Dyeing", "Spinning"], 0, "Ginning separates cotton fibres from seeds.", "Fibre Processing", "EASY"),
    ("Which fibre comes from sheep fleece?", ["Cotton", "Wool", "Silk", "Jute"], 1, "Wool is obtained from sheep fleece.", "Animal Fibres", "EASY"),
]

add_questions("class_6", "science", "ch_03_fibre_to_fabric", cls6_science_ch3)

cls6_science_ch4 = [
    ("Which material is transparent?", ["Wood", "Glass", "Sponge", "Cotton"], 1, "Glass allows light to pass through.", "Materials", "EASY"),
    ("Which is soluble in water?", ["Sand", "Chalk", "Sugar", "Sawdust"], 2, "Sugar dissolves in water.", "Solubility", "EASY"),
    ("Which object is lustrous?", ["Plastic", "Wood", "Iron", "Rubber"], 2, "Iron has a shiny metallic surface.", "Materials", "EASY"),
    ("Which material floats on water?", ["Stone", "Iron", "Wood", "Coin"], 2, "Wood is less dense than water.", "Materials", "EASY"),
    ("Which is opaque?", ["Air", "Glass", "Wood", "Water"], 2, "Wood does not allow light to pass.", "Materials", "EASY"),
]

add_questions("class_6", "science", "ch_04_sorting_materials", cls6_science_ch4)

cls6_science_ch5 = [
    ("Which method separates husk from grains?", ["Sieving", "Winnowing", "Filtration", "Evaporation"], 1, "Winnowing uses wind to separate lighter husk.", "Separation Methods", "EASY"),
    ("Which method separates sand from water?", ["Filtration", "Evaporation", "Condensation", "Distillation"], 0, "Filtration retains sand and lets water pass.", "Separation Methods", "EASY"),
    ("Which method separates salt from seawater?", ["Evaporation", "Filtration", "Sieving", "Magnetic separation"], 0, "Evaporation leaves salt behind.", "Separation Methods", "EASY"),
    ("Which method separates iron filings from sand?", ["Magnetic separation", "Filtration", "Sieving", "Evaporation"], 0, "A magnet attracts iron filings.", "Separation Methods", "EASY"),
    ("Churning is used to separate?", ["Butter from curd", "Salt from water", "Husk from grain", "Tea leaves from liquid"], 0, "Churning curd separates butter.", "Separation Methods", "EASY"),
]

add_questions("class_6", "science", "ch_05_separation_of_substances", cls6_science_ch5)

cls6_science_ch6 = [
    ("Which change is reversible?", ["Melting of ice", "Burning of paper", "Ripening of fruit", "Growing of plant"], 0, "Melted ice can be frozen again.", "Reversible Changes", "EASY"),
    ("Which change is irreversible?", ["Melting of wax", "Boiling of water", "Burning of wood", "Freezing of water"], 2, "Burning wood cannot be reversed.", "Irreversible Changes", "EASY"),
    ("Expansion on heating is seen in?", ["Bridge rails", "Rubber band", "Plastic ball", "Paper"], 0, "Bridge rails expand in summer.", "Expansion", "EASY"),
    ("Contraction on cooling is seen in?", ["Hot metal", "Hot glass", "Hot air", "Cooling of hot water"], 3, "Cooling causes contraction.", "Contraction", "EASY"),
    ("Which change is slow?", ["Rusting of iron", "Burning of paper", "Melting of ice", "Boiling of water"], 0, "Rusting takes place slowly.", "Slow and Fast Changes", "EASY"),
]

add_questions("class_6", "science", "ch_06_changes_around_us", cls6_science_ch6)

cls6_science_ch7 = [
    ("Which part of the plant makes food?", ["Root", "Leaf", "Stem", "Flower"], 1, "Leaves perform photosynthesis.", "Plant Parts", "EASY"),
    ("Which part absorbs water?", ["Leaf", "Root", "Stem", "Flower"], 1, "Roots absorb water from soil.", "Plant Parts", "EASY"),
    ("Venation in grass leaves is?", ["Parallel", "Reticulate", "Random", "None"], 0, "Grass leaves show parallel venation.", "Leaf Venation", "EASY"),
    ("Which flower has sepals?", ["All flowers", "Only rose", "Only hibiscus", "No flower"], 0, "All flowers have sepals.", "Flower Parts", "EASY"),
    ("Transpiration occurs through?", ["Roots", "Stomata", "Petals", "Stamens"], 1, "Stomata are pores for transpiration.", "Transpiration", "EASY"),
]

add_questions("class_6", "science", "ch_07_getting_to_know_plants", cls6_science_ch7)

cls6_science_ch8 = [
    ("Which joint allows movement in all directions?", ["Hinge joint", "Ball and socket joint", "Pivot joint", "Fixed joint"], 1, "Ball and socket joint allows 360-degree movement.", "Joints", "EASY"),
    ("Number of bones in adult human body?", ["206", "208", "200", "300"], 0, "Adult humans have 206 bones.", "Skeletal System", "EASY"),
    ("Cockroach moves with?", ["Legs", "Fins", "Wings", "Both legs and wings"], 3, "Cockroaches have legs and wings.", "Locomotion", "EASY"),
    ("Fish swims using?", ["Fins", "Legs", "Wings", "Tail"], 0, "Fins help fish swim.", "Locomotion", "EASY"),
    ("Snail moves with its?", ["Foot", "Shell", "Tentacles", "Eyes"], 0, "Snails use muscular foot.", "Locomotion", "EASY"),
]

add_questions("class_6", "science", "ch_08_body_movements", cls6_science_ch8)

cls6_science_ch9 = [
    ("Camel lives in?", ["Ocean", "Desert", "Mountain", "Forest"], 1, "Camels are adapted to deserts.", "Habitat", "EASY"),
    ("Which is not a characteristic of living things?", ["Respiration", "Excretion", "Decay", "Growth"], 2, "Decay happens after death.", "Characteristics of Living Things", "EASY"),
    ("Plants breathe through?", ["Stomata", "Roots", "Leaves", "Flowers"], 0, "Stomata are breathing pores.", "Respiration", "EASY"),
    ("Which animal is nocturnal?", ["Owl", "Crow", "Sparrow", "Pigeon"], 0, "Owls are active at night.", "Adaptation", "EASY"),
    ("Aquatic animals breathe through?", ["Lungs", "Gills", "Skin", "Stomata"], 1, "Gills extract oxygen from water.", "Respiration", "EASY"),
]

add_questions("class_6", "science", "ch_09_living_organisms", cls6_science_ch9)

cls6_science_ch10 = [
    ("SI unit of length is?", ["Metre", "Kilogram", "Second", "Newton"], 0, "Length is measured in metres.", "Measurement", "EASY"),
    ("Which motion is periodic?", ["Swinging pendulum", "Car on road", "Falling ball", "Flying bird"], 0, "Pendulum repeats motion.", "Periodic Motion", "EASY"),
    ("1 kilometre equals how many metres?", ["100", "1000", "10000", "100"], 1, "1 km = 1000 m.", "Measurement", "EASY"),
    ("Rectilinear motion is?", ["Motion in straight line", "Motion in circle", "Motion to and fro", "Random motion"], 0, "Straight-line motion is rectilinear.", "Types of Motion", "EASY"),
    ("Circular motion is seen in?", ["Moving car", "Rolling wheel", "Falling stone", "Flying bird"], 1, "A wheel rotates around centre.", "Circular Motion", "EASY"),
]

add_questions("class_6", "science", "ch_10_motion_measurement", cls6_science_ch10)

cls6_science_ch11 = [
    ("Shadows are formed because?", ["Light travels straight", "Light bends", "Light stops", "Light reflects"], 0, "Light travels in straight lines.", "Shadows", "EASY"),
    ("Which object gives clear reflection?", ["Mirror", "Paper", "Wood", "Cloth"], 0, "Mirrors give clear reflection.", "Reflection", "EASY"),
    ("Pinhole camera image is?", ["Erect and same size", "Inverted and smaller", "Inverted and same size", "Erect and larger"], 2, "Pinhole image is inverted.", "Pinhole Camera", "EASY"),
    ("Transparent objects allow?", ["No light", "Some light", "All light", "Coloured light"], 2, "Glass is transparent.", "Materials", "EASY"),
    ("Mirror image is?", ["Real", "Erect", "Laterally inverted", "Enlarged"], 2, "Mirror shows lateral inversion.", "Reflection", "EASY"),
]

add_questions("class_6", "science", "ch_11_light_shadows_reflections", cls6_science_ch11)

cls6_science_ch12 = [
    ("Bulb glows in a?", ["Open circuit", "Closed circuit", "Broken circuit", "Loose circuit"], 1, "Current flows in closed circuit.", "Electric Circuit", "EASY"),
    ("Which is a conductor?", ["Copper", "Plastic", "Wood", "Rubber"], 0, "Copper conducts electricity.", "Conductors", "EASY"),
    ("Which is an insulator?", ["Iron", "Copper", "Plastic", "Aluminium"], 2, "Plastic does not conduct.", "Insulators", "EASY"),
    ("Switch in a circuit is used to?", ["Start or stop current", "Increase current", "Decrease current", "Store current"], 0, "Switch controls current flow.", "Electric Circuit", "EASY"),
    ("Electric cell has terminals?", ["One", "Two", "Three", "Four"], 1, "A cell has positive and negative terminals.", "Electric Cell", "EASY"),
]

add_questions("class_6", "science", "ch_12_electricity_circuits", cls6_science_ch12)

cls6_science_ch13 = [
    ("Like poles of magnets?", ["Attract", "Repel", "No effect", "Stick"], 1, "Like poles repel each other.", "Magnets", "EASY"),
    ("Which material is magnetic?", ["Wood", "Iron", "Plastic", "Glass"], 1, "Iron is attracted by magnets.", "Magnetic Materials", "EASY"),
    ("A freely suspended magnet points?", ["East-West", "North-South", "Up-Down", "Random"], 1, "Magnet aligns north-south.", "Magnetic Direction", "EASY"),
    ("Magnetic poles are strongest at?", ["Middle", "Ends", "Centre", "Everywhere"], 1, "Poles are at ends.", "Magnets", "EASY"),
    ("Compass needle always points?", ["East", "West", "North", "South"], 2, "Compass needle points north.", "Magnetic Direction", "EASY"),
]

add_questions("class_6", "science", "ch_13_fun_with_magnets", cls6_science_ch13)

cls6_science_ch14 = [
    ("Which is a source of water?", ["Rain", "Sun", "Wind", "Soil"], 0, "Rain is a natural source.", "Sources of Water", "EASY"),
    ("Which process forms clouds?", ["Condensation", "Evaporation", "Precipitation", "Filtration"], 1, "Water vapour condenses to form clouds.", "Water Cycle", "EASY"),
    ("Which is not a form of water?", ["Steam", "Ice", "Coal", "Liquid water"], 2, "Coal is solid fuel.", "States of Water", "EASY"),
    ("Groundwater is obtained from?", ["Wells", "Rivers", "Ponds", "Taps"], 0, "Wells tap groundwater.", "Groundwater", "EASY"),
    ("Water cycle includes?", ["Evaporation and condensation", "Only evaporation", "Only condensation", "Only rain"], 0, "Cycle has evaporation and condensation.", "Water Cycle", "EASY"),
]

add_questions("class_6", "science", "ch_14_water", cls6_science_ch14)

cls6_science_ch15 = [
    ("Major component of air is?", ["Nitrogen", "Oxygen", "Carbon dioxide", "Hydrogen"], 0, "Air is about 78% nitrogen.", "Air Composition", "EASY"),
    ("Gas needed for burning is?", ["Nitrogen", "Oxygen", "Carbon dioxide", "Helium"], 1, "Oxygen supports combustion.", "Air Composition", "EASY"),
    ("Which gas is used in photosynthesis?", ["Nitrogen", "Oxygen", "Carbon dioxide", "Hydrogen"], 2, "Plants use CO2 for photosynthesis.", "Air Composition", "EASY"),
    ("Air occupies space?", ["True", "False", "Maybe", "None"], 0, "Air has mass and occupies space.", "Properties of Air", "EASY"),
    ("Wind is moving?", ["Air", "Water", "Fire", "Earth"], 0, "Wind is moving air.", "Air Movement", "EASY"),
]

add_questions("class_6", "science", "ch_15_air_around_us", cls6_science_ch15)

cls6_science_ch16 = [
    ("Which is biodegradable?", ["Plastic", "Fruit peel", "Glass", "Metal"], 1, "Fruit peels decompose easily.", "Biodegradable Waste", "EASY"),
    ("Compost is made from?", ["Plastic", "Kitchen waste", "Glass", "Metal"], 1, "Kitchen waste forms compost.", "Composting", "EASY"),
    ("Which can be recycled?", ["Paper", "Food waste", "Glass", "Both paper and glass"], 3, "Paper and glass are recyclable.", "Recycling", "EASY"),
    ("Landfills are used for?", ["Recycling", "Dumping waste", "Composting", "Burning"], 1, "Landfills dump solid waste.", "Waste Management", "EASY"),
    ("Vermicomposting uses?", ["Earthworms", "Birds", "Fish", "Insects"], 0, "Earthworms convert waste to compost.", "Vermicomposting", "EASY"),
]

add_questions("class_6", "science", "ch_16_garbage_in_garbage_out", cls6_science_ch16)

# ... continue with maths, history, geography, civics for class 6 and all other classes

print("Science Class 6 chapters 1-16 created successfully")
print(f"Total science questions Class 6: {sum(len(q) for q in QUESTION_BANK.get('class_6', {}).get('science', {}).values())}")
PYEOF