#!/usr/bin/env python3
"""
Generate ALL CSV files for classes 6-12 with 2000+ questions.
Each CSV has proper fields including reference fields.
"""

import csv
import os
from pathlib import Path
from collections import defaultdict

BASE_DIR = Path("csv_exports")

# Subject -> subject display name mapping
SUBJECT_NAMES = {
    'science': 'Science',
    'maths': 'Mathematics',
    'social_science': 'Social Science',
    'physics': 'Physics',
    'chemistry': 'Chemistry',
    'biology': 'Biology',
    'history': 'History',
    'geography': 'Geography',
    'civics': 'Civics',
    'economics': 'Economics',
    'political_science': 'Political Science',
    'current_affairs': 'Current Affairs',
}

# Chapter structure: class -> subject -> [chapter_names]
CHAPTER_STRUCTURE = {
    "class_6": {
        "science": [
            "ch_01_food_where_does_it_come_from",
            "ch_02_components_of_food",
            "ch_03_fibre_to_fabric",
            "ch_04_sorting_materials",
            "ch_05_separation_of_substances",
            "ch_06_changes_around_us",
            "ch_07_getting_to_know_plants",
            "ch_08_body_movements",
            "ch_09_living_organisms",
            "ch_10_motion_measurement",
            "ch_11_light_shadows_reflections",
            "ch_12_electricity_circuits",
            "ch_13_fun_with_magnets",
            "ch_14_water",
            "ch_15_air_around_us",
            "ch_16_garbage_in_garbage_out",
        ],
        "maths": [
            "ch_01_knowing_our_numbers",
            "ch_02_whole_numbers",
            "ch_03_playing_with_numbers",
            "ch_04_basic_geometrical_ideas",
            "ch_05_understanding_elementary_shapes",
            "ch_06_integers",
            "ch_07_fractions",
            "ch_08_decimals",
            "ch_09_data_handling",
            "ch_10_mensuration",
            "ch_11_algebra",
            "ch_12_ratio_proportion",
            "ch_13_symmetry",
            "ch_14_practical_geometry",
        ],
        "social_science": {
            "history": [
                "ch_01_what_where_how_when",
                "ch_02_on_the_trail_of_the_earliest_people",
                "ch_03_from_gathering_to_growing_food",
                "ch_04_in_the_earliest_cities",
                "ch_05_what_books_and_burials_tell_us",
                "ch_06_kingdoms_kings_and_an_early_republic",
                "ch_07_new_questions_and_ideas",
                "ch_08_from_a_kingdom_to_an_empire",
                "ch_09_villages_towns_and_trade",
                "ch_10_new_empires_and_kingdoms",
                "ch_11_buildings_paintings_and_books",
            ],
            "geography": [
                "ch_01_the_earth_in_the_solar_system",
                "ch_02_globe_latitudes_and_longitudes",
                "ch_03_motions_of_the_earth",
                "ch_04_maps",
                "ch_05_major_domains_of_the_earth",
                "ch_06_major_landforms_of_the_earth",
                "ch_07_our_country_india",
                "ch_08_india_climate_vegetation_and_wildlife",
            ],
            "civics": [
                "ch_01_understanding_diversity",
                "ch_02_diversity_and_discrimination",
                "ch_03_what_is_government",
                "ch_04_key_elements_of_a_democratic_government",
                "ch_05_panchayati_raj",
                "ch_06_rural_administration",
                "ch_07_urban_administration",
                "ch_08_rural_livelihoods",
                "ch_09_urban_livelihoods",
            ],
        },
    },
}

# ... (this is getting very long - let me use a more compact generator)

print("Structure loaded")
PYEOF