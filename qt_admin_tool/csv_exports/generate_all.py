#!/usr/bin/env python3
"""Populate all CSV question files with data including LaTeX formula support."""

import csv
import re
from pathlib import Path

BASE_DIR = Path(__file__).resolve().parent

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
    'political_science': 'Political Science',
    'economics': 'Economics',
}

# Question templates with matched LaTeX + Unicode display formulas
# Format: (question_text, options, correct_idx, explanation, topic, difficulty, latex_formula, display_formula)
QUESTION_TEMPLATES = {
    "science": [
        ("What is density?", ["Mass per unit volume", "Volume per unit mass", "Mass × Volume", "Volume × Density"], 0, "Density is defined as mass divided by volume (ρ = m/V).", "General Concept", "EASY", "$\\rho = \\frac{m}{V}$", "ρ = m / V"),
        ("Which of the following is a physical change?", ["Melting of ice", "Burning of wood", "Rusting of iron", "Digestion of food"], 0, "Melting of ice is a physical change as no new substance is formed.", "Physical Change", "EASY", "", ""),
        ("The SI unit of force is:", ["Newton", "Joule", "Watt", "Pascal"], 0, "Force is measured in Newtons (N) in the SI system.", "Units", "EASY", "$F = ma$", "F = ma"),
        ("Speed is calculated as:", ["Distance ÷ Time", "Time ÷ Distance", "Distance × Time", "Mass × Velocity"], 0, "Speed = Distance / Time", "Motion", "EASY", "$\\text{speed} = \\frac{\\text{distance}}{\\text{time}}$", "speed = distance / time"),
        ("Which law states that action and reaction are equal and opposite?", ["Newton's Third Law", "Newton's First Law", "Newton's Second Law", "Law of Gravitation"], 0, "Newton's Third Law states that every action has an equal and opposite reaction.", "Laws", "MEDIUM", "$F_{action} = -F_{reaction}$", "F(action) = −F(reaction)"),
    ],
    "maths": [
        ("What is the value of x in x + 5 = 12?", ["7", "5", "12", "17"], 0, "Subtract 5 from 12: x = 12 - 5 = 7.", "Algebra", "EASY", "$x + 5 = 12$", "x + 5 = 12"),
        ("Solve for x: 2x = 10", ["x = 5", "x = 10", "x = 2", "x = 20"], 0, "Divide both sides by 2: x = 10 / 2 = 5.", "Algebra", "EASY", "$2x = 10$", "2x = 10"),
        ("The area of a circle with radius r is:", ["πr²", "2πr", "πd", "4/3 πr³"], 0, "Area of circle = π × radius²", "Geometry", "EASY", "$A = \\pi r^2$", "A = π r²"),
        ("What is the value of √16?", ["4", "8", "2", "16"], 0, "√16 = 4 because 4 × 4 = 16.", "Arithmetic", "EASY", "$\\sqrt{16} = 4$", "√16 = 4"),
        ("Simplify: 3x + 5x", ["8x", "15x", "2x", "35x"], 0, "Combine like terms: 3x + 5x = 8x.", "Algebra", "EASY", "$3x + 5x = 8x$", "3x + 5x = 8x"),
    ],
    "physics": [
        ("What is the SI unit of force?", ["Newton", "Joule", "Watt", "Pascal"], 0, "Force is measured in Newtons (N) in SI units.", "Units", "EASY", "$F = ma$", "F = ma"),
        ("According to Newton's Second Law, F = ma means:", ["Force = mass × acceleration", "Force = mass × velocity", "Force = mass × time", "Force = acceleration × time"], 0, "Newton's Second Law states F = ma where m is mass and a is acceleration.", "Motion", "MEDIUM", "$F = ma$", "F = ma"),
        ("The formula for kinetic energy is:", ["KE = ½mv²", "KE = mv²", "KE = mgh", "KE = ½mv"], 0, "Kinetic Energy = ½ × mass × velocity²", "Energy", "MEDIUM", "$KE = \\frac{1}{2}mv^2$", "KE = ½mv²"),
        ("Ohm's Law states that V =:", ["IR", "I/R", "R/I", "I × R²"], 0, "Ohm's Law: Voltage = Current × Resistance (V = IR)", "Electricity", "MEDIUM", "$V = IR$", "V = I × R"),
        ("The SI unit of energy is:", ["Joule", "Newton", "Watt", "Pascal"], 0, "Energy is measured in Joules (J) in SI units.", "Units", "EASY", "", ""),
    ],
    "chemistry": [
        ("The chemical formula of water is:", ["H₂O", "CO₂", "NaCl", "CH₄"], 0, "Water consists of 2 hydrogen atoms and 1 oxygen atom: H₂O.", "Chemical Formulae", "EASY", "$H_2O$", "H₂O"),
        ("Carbon dioxide has the formula:", ["CO₂", "CO", "C₂O", "CO₃"], 0, "Carbon dioxide has 1 carbon and 2 oxygen atoms: CO₂.", "Chemical Formulae", "EASY", "$CO_2$", "CO₂"),
        ("Which element has the symbol Na?", ["Sodium", "Nitrogen", "Neon", "Nickel"], 0, "Na is the chemical symbol for Sodium (from Latin 'Natrium').", "Periodic Table", "EASY", "$Na$", "Na"),
        ("The chemical formula of methane is:", ["CH₄", "C₂H₆", "C₃H₈", "CH₃"], 0, "Methane has 1 carbon and 4 hydrogen atoms: CH₄.", "Chemical Formulae", "EASY", "$CH_4$", "CH₄"),
        ("In the reaction 2H₂ + O₂ → 2H₂O, water is the:", ["Product", "Reactant", "Catalyst", "Byproduct"], 0, "Water (H₂O) is formed as a product of the reaction.", "Chemical Reactions", "MEDIUM", "$2H_2 + O_2 \\rightarrow 2H_2O$", "2H₂ + O₂ → 2H₂O"),
    ],
    "biology": [
        ("The function of the nucleus is:", ["Control cell activities", "Produce energy", "Store water", "Make proteins"], 0, "The nucleus controls cellular activities and contains genetic material.", "Cell Biology", "EASY", "", ""),
        ("Photosynthesis occurs in:", ["Chloroplasts", "Mitochondria", "Ribosomes", "Cell membrane"], 0, "Chloroplasts contain chlorophyll for photosynthesis.", "Cell Biology", "EASY", "", ""),
        ("Red blood cells contain:", ["Hemoglobin", "Insulin", "Glucose", "Oxygen only"], 0, "Hemoglobin in RBCs carries oxygen throughout the body.", "Human Body", "EASY", "", ""),
        ("Plants absorb water through:", ["Roots", "Leaves", "Stem", "Flowers"], 0, "Root hairs absorb water and minerals from the soil.", "Plant Biology", "EASY", "", ""),
        ("DNA stands for:", ["Deoxyribonucleic acid", "Ribonucleic acid", "Protein acid", "Cell acid"], 0, "DNA = Deoxyribonucleic Acid, the genetic material.", "Genetics", "MEDIUM", "", ""),
    ],
    "history": [
        ("Who was the first President of India?", ["Dr. Rajendra Prasad", "Dr. S. Radhakrishnan", "Jawaharlal Nehru", "Sardar Patel"], 0, "Dr. Rajendra Prasad was the first President of independent India.", "Modern India", "EASY", "", ""),
        ("The French Revolution began in:", ["1789", "1776", "1848", "1917"], 0, "The French Revolution started in 1789 with the storming of the Bastille.", "World History", "EASY", "", ""),
        ("The Indus Valley Civilization is also called:", ["Harappan Civilization", "Vedic Civilization", "Mauryan Civilization", "Gupta Civilization"], 0, "Indus Valley is named after Harappa, its first excavated site.", "Ancient India", "EASY", "", ""),
        ("Mahatma Gandhi was born in:", ["1869", "1858", "1885", "1900"], 0, "Mahatma Gandhi was born on October 2, 1869 in Porbandar.", "Modern India", "EASY", "", ""),
        ("The Battle of Plassey was fought in:", ["1757", "1761", "1764", "1765"], 0, "The Battle of Plassey took place in 1757 between Siraj-ud-Daulah and Robert Clive.", "Modern India", "MEDIUM", "", ""),
    ],
    "geography": [
        ("The largest continent is:", ["Asia", "Africa", "Europe", "North America"], 0, "Asia is the largest continent by both area and population.", "Physical Geography", "EASY", "", ""),
        ("The longest river in the world is:", ["Nile", "Amazon", "Yangtze", "Mississippi"], 0, "The Nile River in Africa is approximately 6,650 km long.", "Physical Geography", "EASY", "", ""),
        ("The capital of India is:", ["New Delhi", "Mumbai", "Kolkata", "Chennai"], 0, "New Delhi is the capital city of India.", "Political Geography", "EASY", "", ""),
        ("The largest ocean is:", ["Pacific Ocean", "Atlantic Ocean", "Indian Ocean", "Arctic Ocean"], 0, "The Pacific Ocean covers the largest area on Earth.", "Physical Geography", "EASY", "", ""),
        ("Mount Everest is located in:", ["Nepal", "India", "China", "Bhutan"], 0, "Mount Everest is in the Himalayas on the border of Nepal and China.", "Physical Geography", "MEDIUM", "", ""),
    ],
    "civics": [
        ("The head of the Indian Union is:", ["President", "Prime Minister", "Vice President", "Chief Justice"], 0, "The President is the constitutional head of the Indian Union.", "Indian Polity", "EASY", "", ""),
        ("The Parliament of India has:", ["Two Houses", "One House", "Three Houses", "Four Houses"], 0, "Indian Parliament has Lok Sabha and Rajya Sabha (bicameral).", "Indian Polity", "EASY", "", ""),
        ("The highest court in India is:", ["Supreme Court", "High Court", "District Court", "Sessions Court"], 0, "The Supreme Court of India is the apex judicial body.", "Indian Polity", "EASY", "", ""),
        ("The fundamental rights are given in:", ["Part III", "Part IV", "Part I", "Part II"], 0, "Fundamental Rights are enshrined in Part III of the Indian Constitution.", "Indian Polity", "MEDIUM", "", ""),
        ("The Prime Minister of India is appointed by:", ["President", "Prime Minister", "Parliament", "Chief Justice"], 0, "The President appoints the Prime Minister of India.", "Indian Polity", "EASY", "", ""),
    ],
}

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
    "class_7": {
        "science": [
            "ch_01_nutrition_in_plants",
            "ch_02_nutrition_in_animals",
            "ch_03_fibre_to_fabric",
            "ch_04_heat",
            "ch_05_acids_bases_salts",
            "ch_06_physical_chemical_changes",
            "ch_07_weather_climate_adaptations",
            "ch_08_winds_storms_cyclones",
            "ch_09_soil",
            "ch_10_respiration_in_organisms",
            "ch_11_transportation_in_animals_plants",
            "ch_12_reproduction_in_plants",
            "ch_13_motion_and_time",
            "ch_14_electric_current_effects",
            "ch_15_light",
            "ch_16_water_precious_resource",
            "ch_17_forests_our_lifeline",
            "ch_18_wastewater_story",
        ],
        "maths": [
            "ch_01_integers",
            "ch_02_fractions_decimals",
            "ch_03_data_handling",
            "ch_04_simple_equations",
            "ch_05_lines_angles",
            "ch_06_triangle_properties",
            "ch_07_congruence_triangles",
            "ch_08_comparing_quantities",
            "ch_09_rational_numbers",
            "ch_10_practical_geometry",
            "ch_11_perimeter_area",
            "ch_12_algebraic_expressions",
            "ch_13_exponents_powers",
            "ch_14_symmetry",
            "ch_15_visualising_solid_shapes",
        ],
        "social_science": {
            "history": [
                "ch_01_tracing_changes",
                "ch_02_new_kings_kingdoms",
                "ch_03_delhi_sultans",
                "ch_04_mughal_empire",
                "ch_05_rulers_buildings",
                "ch_06_towns_traders_craftspersons",
                "ch_07_tribes_nomads_settled_communities",
                "ch_08_devotional_paths",
                "ch_09_making_regional_cultures",
                "ch_10_eighteenth_century_political_formations",
            ],
            "geography": [
                "ch_01_environment",
                "ch_02_inside_our_earth",
                "ch_03_our_changing_earth",
                "ch_04_air",
                "ch_05_water",
                "ch_06_natural_vegetation_wildlife",
                "ch_07_human_environment_settlement_transport_communication",
                "ch_08_human_environment_interactions_tropical_subtropical",
                "ch_09_life_in_temperate_grasslands",
                "ch_10_life_in_deserts",
            ],
            "civics": [
                "ch_01_on_equality",
                "ch_02_role_of_government_in_health",
                "ch_03_how_state_government_works",
                "ch_04_growing_up_as_boys_and_girls",
                "ch_05_women_change_the_world",
                "ch_06_understanding_media",
                "ch_07_understanding_advertising",
                "ch_08_markets_around_us",
                "ch_09_a_shirt_in_the_market",
            ],
        },
    },
    "class_8": {
        "science": [
            "ch_01_crop_production_management",
            "ch_02_microorganisms",
            "ch_03_synthetic_fibres_plastics",
            "ch_04_metals_non_metals",
            "ch_05_coal_petroleum",
            "ch_06_combustion_flame",
            "ch_07_conservation_plants_animals",
            "ch_08_cell_structure_functions",
            "ch_09_reproduction_animals",
            "ch_10_reaching_age_adolescence",
            "ch_11_force_pressure",
            "ch_12_friction",
            "ch_13_sound",
            "ch_14_chemical_effects_electric_current",
            "ch_15_some_natural_phenomena",
            "ch_16_light",
            "ch_17_stars_solar_system",
            "ch_18_pollution_air_water",
        ],
        "maths": [
            "ch_01_rational_numbers",
            "ch_02_linear_equations",
            "ch_03_understanding_quadrilaterals",
            "ch_04_data_handling",
            "ch_05_squares_square_roots",
            "ch_06_cubes_cube_roots",
            "ch_07_comparing_quantities",
            "ch_08_algebraic_expressions",
            "ch_09_mensuration",
            "ch_10_exponents_powers",
            "ch_11_direct_inverse_proportions",
            "ch_12_factorisation",
            "ch_13_introduction_graphs",
            "ch_14_playing_with_numbers",
        ],
        "social_science": {
            "history": [
                "ch_01_how_when_where",
                "ch_02_from_trade_to_territory",
                "ch_03_ruling_the_countryside",
                "ch_04_tribals_dikus_vision_golden_age",
                "ch_05_when_people_rebel",
                "ch_06_weavers_iron_smelters_factory_owners",
                "ch_07_civilising_native_educating_nation",
                "ch_08_women_caste_reform",
                "ch_09_changing_world_visual_arts",
                "ch_10_making_national_movement",
            ],
            "geography": [
                "ch_01_resources",
                "ch_02_land_soil_water_natural_vegetation_wildlife",
                "ch_03_mineral_power_resources",
                "ch_04_agriculture",
                "ch_05_industries",
                "ch_06_human_resources",
            ],
            "civics": [
                "ch_01_indian_constitution",
                "ch_02_understanding_secularism",
                "ch_03_why_do_we_need_parliament",
                "ch_04_understanding_laws",
                "ch_05_judiciary",
                "ch_06_understanding_marginalisation",
                "ch_07_confronting_marginalisation",
                "ch_08_public_facilities",
                "ch_09_law_social_justice",
            ],
        },
    },
    "class_9": {
        "science": [
            "ch_01_matter_in_our_surroundings",
            "ch_02_is_matter_around_us_pure",
            "ch_03_atoms_and_molecules",
            "ch_04_structure_of_the_atom",
            "ch_05_the_fundamental_unit_of_life",
            "ch_06_tissues",
            "ch_07_diversity_in_living_organisms",
            "ch_08_motion",
            "ch_09_force_and_laws_of_motion",
            "ch_10_gravitation",
            "ch_11_work_and_energy",
            "ch_12_sound",
            "ch_13_why_do_we_fall_ill",
            "ch_14_natural_resources",
            "ch_15_improvement_in_food_resources",
        ],
        "maths": [
            "ch_01_number_systems",
            "ch_02_polynomials",
            "ch_03_coordinate_geometry",
            "ch_04_linear_equations_in_two_variables",
            "ch_05_introduction_to_euclids_geometry",
            "ch_06_lines_and_angles",
            "ch_07_triangles",
            "ch_08_quadrilaterals",
            "ch_09_areas_of_parallelograms_and_triangles",
            "ch_10_circles",
            "ch_11_constructions",
            "ch_12_herons_formula",
            "ch_13_surface_areas_and_volumes",
            "ch_14_statistics",
            "ch_15_probability",
        ],
        "social_science": {
            "history": [
                "ch_01_the_french_revolution",
                "ch_02_socialism_in_europe_and_the_russian_revolution",
                "ch_03_nazism_and_the_rise_of_hitler",
                "ch_04_forest_society_and_colonialism",
                "ch_05_pastoralists_in_the_modern_world",
                "ch_06_peasants_and_farmers",
                "ch_07_history_and_sport_the_story_of_cricket",
                "ch_08_clothing_a_social_history",
            ],
            "geography": [
                "ch_01_india_size_and_location",
                "ch_02_physical_features_of_india",
                "ch_03_drainage",
                "ch_04_climate",
                "ch_05_natural_vegetation_and_wildlife",
                "ch_06_population",
            ],
            "civics": [
                "ch_01_what_is_democracy_why_democracy",
                "ch_02_constitutional_design",
                "ch_03_electoral_politics",
                "ch_04_working_of_institutions",
                "ch_05_democratic_rights",
            ],
            "economics": [
                "ch_01_the_story_of_village_palampur",
                "ch_02_people_as_resource",
                "ch_03_poverty_as_a_challenge",
                "ch_04_food_security_in_india",
            ],
        },
    },
    "class_10": {
        "science": [
            "ch_01_chemical_reactions_and_equations",
            "ch_02_acids_bases_salts",
            "ch_03_metals_non_metals",
            "ch_04_carbon_and_its_compounds",
            "ch_05_periodic_classification_of_elements",
            "ch_06_life_processes",
            "ch_07_control_and_coordination",
            "ch_08_how_do_organisms_reproduce",
            "ch_09_heredity_and_evolution",
            "ch_10_light_reflection_and_refraction",
            "ch_11_the_human_eye_and_the_colourful_world",
            "ch_12_electricity",
            "ch_13_magnetic_effects_of_electric_current",
            "ch_14_sources_of_energy",
            "ch_15_our_environment",
            "ch_16_sustainable_management_of_natural_resources",
        ],
        "maths": [
            "ch_01_real_numbers",
            "ch_02_polynomials",
            "ch_03_pair_of_linear_equations_in_two_variables",
            "ch_04_quadratic_equations",
            "ch_05_arithmetic_progressions",
            "ch_06_triangles",
            "ch_07_coordinate_geometry",
            "ch_08_introduction_to_trigonometry",
            "ch_09_some_applications_of_trigonometry",
            "ch_10_circles",
            "ch_11_constructions",
            "ch_12_areas_related_to_circles",
            "ch_13_surface_areas_and_volumes",
            "ch_14_statistics",
            "ch_15_probability",
        ],
        "social_science": {
            "history": [
                "ch_01_the_rise_of_nationalism_in_europe",
                "ch_02_nationalism_in_india",
                "ch_03_the_making_of_a_global_world",
                "ch_04_the_age_of_industrialisation",
                "ch_05_print_culture_and_the_modern_world",
            ],
            "geography": [
                "ch_01_resources_and_development",
                "ch_02_forest_and_wildlife_resources",
                "ch_03_water_resources",
                "ch_04_agriculture",
                "ch_05_minerals_and_energy_resources",
                "ch_06_manufacturing_industries",
                "ch_07_lifelines_of_national_economy",
            ],
            "civics": [
                "ch_01_power_sharing",
                "ch_02_federalism",
                "ch_03_democracy_and_diversity",
                "ch_04_gender_religion_and_caste",
                "ch_05_popular_struggles_and_movements",
                "ch_06_political_parties",
                "ch_07_outcomes_of_democracy",
                "ch_08_challenges_to_democracy",
            ],
            "economics": [
                "ch_01_development",
                "ch_02_sectors_of_the_indian_economy",
                "ch_03_money_and_credit",
                "ch_04_globalisation_and_the_indian_economy",
                "ch_05_consumer_rights",
            ],
        },
    },
    "class_11": {
        "physics": [
            "ch_01_physical_world",
            "ch_02_units_and_measurements",
            "ch_03_motion_in_a_straight_line",
            "ch_04_motion_in_a_plane",
            "ch_05_laws_of_motion",
            "ch_06_work_energy_and_power",
            "ch_07_system_of_particles_and_rotational_motion",
            "ch_08_gravitation",
            "ch_09_mechanical_properties_of_solids",
            "ch_10_mechanical_properties_of_fluids",
            "ch_11_thermal_properties_of_matter",
            "ch_12_thermodynamics",
            "ch_13_kinetic_theory",
            "ch_14_oscillations",
            "ch_15_waves",
        ],
        "chemistry": [
            "ch_01_some_basic_concepts_of_chemistry",
            "ch_02_structure_of_atom",
            "ch_03_classification_of_elements_and_periodicity_in_properties",
            "ch_04_chemical_bonding_and_molecular_structure",
            "ch_05_states_of_matter",
            "ch_06_thermodynamics",
            "ch_07_equilibrium",
            "ch_08_redox_reactions",
            "ch_09_hydrogen",
            "ch_10_the_s_block_elements",
            "ch_11_the_p_block_elements",
            "ch_12_organic_chemistry_some_basic_principles_and_techniques",
            "ch_13_hydrocarbons",
            "ch_14_environmental_chemistry",
        ],
        "biology": [
            "ch_01_the_living_world",
            "ch_02_biological_classification",
            "ch_03_plant_kingdom",
            "ch_04_animal_kingdom",
            "ch_05_morphology_of_flowering_plants",
            "ch_06_anatomy_of_flowering_plants",
            "ch_07_structural_organisation_in_animals",
            "ch_08_cell_the_unit_of_life",
            "ch_09_biomolecules",
            "ch_10_cell_cycle_and_cell_division",
            "ch_11_transport_in_plants",
            "ch_12_mineral_nutrition",
            "ch_13_photosynthesis_in_higher_plants",
            "ch_14_respiration_in_plants",
            "ch_15_plant_growth_and_development",
            "ch_16_digestion_and_absorption",
            "ch_17_breathing_and_exchange_of_gases",
            "ch_18_body_fluids_and_circulation",
            "ch_19_excretory_products_and_their_elimination",
            "ch_20_locomotion_and_movement",
            "ch_21_neural_control_and_coordination",
            "ch_22_chemical_coordination_and_integration",
        ],
        "maths": [
            "ch_01_sets",
            "ch_02_relations_and_functions",
            "ch_03_trigonometric_functions",
            "ch_04_principle_of_mathematical_induction",
            "ch_05_complex_numbers_and_quadratic_equations",
            "ch_06_linear_inequalities",
            "ch_07_permutations_and_combinations",
            "ch_08_binomial_theorem",
            "ch_09_sequences_and_series",
            "ch_10_straight_lines",
            "ch_11_conic_sections",
            "ch_12_introduction_to_three_dimensional_geometry",
            "ch_13_limits_and_derivatives",
            "ch_14_mathematical_reasoning",
            "ch_15_statistics",
            "ch_16_probability",
        ],
        "political_science": {
            "indian_constitution_at_work": [
                "ch_01_constitution_why_and_how",
                "ch_02_rights_in_the_indian_constitution",
                "ch_03_election_and_representation",
                "ch_04_executive",
                "ch_05_legislature",
                "ch_06_judiciary",
                "ch_07_federalism",
                "ch_08_local_governments",
                "ch_09_constitution_as_a_living_document",
                "ch_10_the_philosophy_of_the_constitution",
            ],
            "political_theory": [
                "ch_01_political_theory_an_introduction",
                "ch_02_freedom",
                "ch_03_equality",
                "ch_04_social_justice",
                "ch_05_rights",
                "ch_06_citizenship",
                "ch_07_nationalism",
                "ch_08_secularism",
                "ch_09_peace",
                "ch_10_development",
            ],
        },
        "geography": {
            "fundamentals_of_physical_geography": [
                "ch_01_geography_as_a_discipline",
                "ch_02_the_origin_and_evolution_of_the_earth",
                "ch_03_interior_of_the_earth",
                "ch_04_distribution_of_oceans_and_continents",
                "ch_05_minerals_and_rocks",
                "ch_06_geomorphic_processes",
                "ch_07_landforms_and_their_evolution",
                "ch_08_composition_and_structure_of_atmosphere",
                "ch_09_solar_radiation_heat_balance_and_temperature",
                "ch_10_atmospheric_circulation_and_weather_systems",
                "ch_11_water_in_the_atmosphere",
                "ch_12_world_climate_and_climate_change",
                "ch_13_water_oceans",
            ],
            "india_physical_environment": [
                "ch_01_india_location",
                "ch_02_structure_and_physiography",
                "ch_03_drainage_system",
                "ch_04_climate",
                "ch_05_natural_vegetation",
                "ch_06_soils",
                "ch_07_natural_hazards_and_disasters",
                "ch_08_india_natural_vegetation_and_wildlife",
            ],
        },
    },
    "class_12": {
        "physics": [
            "ch_01_electric_charges_and_fields",
            "ch_02_electrostatic_potential_and_capacitance",
            "ch_03_current_electricity",
            "ch_04_moving_charges_and_magnetism",
            "ch_05_magnetism_and_matter",
            "ch_06_electromagnetic_induction",
            "ch_07_alternating_current",
            "ch_08_electromagnetic_waves",
            "ch_09_ray_optics_and_optical_instruments",
            "ch_10_wave_optics",
            "ch_11_dual_nature_of_radiation_and_matter",
            "ch_12_atoms",
            "ch_13_nuclei",
            "ch_14_semiconductor_electronics",
            "ch_15_communication_systems",
        ],
        "chemistry": [
            "ch_01_the_solid_state",
            "ch_02_solutions",
            "ch_03_electrochemistry",
            "ch_04_chemical_kinetics",
            "ch_05_surface_chemistry",
            "ch_06_general_principles_and_processes_of_isolation_of_elements",
            "ch_07_the_p_block_elements",
            "ch_08_the_d_and_f_block_elements",
            "ch_09_coordination_compounds",
            "ch_10_haloalkanes_and_haloarenes",
            "ch_11_alcohols_phenols_and_ethers",
            "ch_12_aldehydes_ketones_and_carboxylic_acids",
            "ch_13_amines",
            "ch_14_biomolecules",
            "ch_15_polymers",
            "ch_16_chemistry_in_everyday_life",
        ],
        "biology": [
            "ch_01_reproduction_in_organisms",
            "ch_02_sexual_reproduction_in_flowering_plants",
            "ch_03_human_reproduction",
            "ch_04_reproductive_health",
            "ch_05_principles_of_inheritance_and_variation",
            "ch_06_molecular_basis_of_inheritance",
            "ch_07_evolution",
            "ch_08_human_health_and_disease",
            "ch_09_strategies_for_enhancement_in_food_production",
            "ch_10_microbes_in_human_welfare",
            "ch_11_biotechnology_principles_and_processes",
            "ch_12_biotechnology_and_its_applications",
            "ch_13_organisms_and_populations",
            "ch_14_ecosystem",
            "ch_15_biodiversity_and_conservation",
            "ch_16_environmental_issues",
        ],
        "maths": [
            "ch_01_relations_and_functions",
            "ch_02_inverse_trigonometric_functions",
            "ch_03_matrices",
            "ch_04_determinants",
            "ch_05_continuity_and_differentiability",
            "ch_06_application_of_derivatives",
            "ch_07_integrals",
            "ch_08_application_of_integrals",
            "ch_09_differential_equations",
            "ch_10_vector_algebra",
            "ch_11_three_dimensional_geometry",
            "ch_12_linear_programming",
            "ch_13_probability",
        ],
        "political_science": {
            "contemporary_world_politics": [
                "ch_01_the_cold_war_era",
                "ch_02_the_end_of_bipolarity",
                "ch_03_us_hegemony_in_world_politics",
                "ch_04_alternative_centres_of_power",
                "ch_05_contemporary_south_asia",
                "ch_06_international_organisations",
                "ch_07_security_in_the_contemporary_world",
                "ch_08_environment_and_natural_resources",
                "ch_09_globalisation",
            ],
            "politics_in_india_since_independence": [
                "ch_01_challenges_of_nation_building",
                "ch_02_era_of_one_party_dominance",
                "ch_03_politics_of_planned_development",
                "ch_04_india_external_relations",
                "ch_05_challenges_to_and_restoration_of_congress_system",
                "ch_06_the_crisis_of_democratic_order",
                "ch_07_regional_aspirations",
                "ch_08_recent_developments_in_indian_politics",
            ],
        },
        "geography": {
            "fundamentals_of_human_geography": [
                "ch_01_human_geography_nature_and_scope",
                "ch_02_the_world_population",
                "ch_03_human_development",
                "ch_04_primary_activities",
                "ch_05_secondary_activities",
                "ch_06_tertiary_and_quaternary_activities",
                "ch_07_transport_communication_and_trade",
                "ch_08_international_trade",
            ],
            "india_people_and_economy": [
                "ch_01_population_distribution_density_growth_and_composition",
                "ch_02_migration_types_causes_and_consequences",
                "ch_03_human_development",
                "ch_04_human_settlements",
                "ch_05_land_resources_and_agriculture",
                "ch_06_water_resources",
                "ch_07_mineral_and_energy_resources",
                "ch_08_manufacturing_industries",
                "ch_09_planning_and_sustainable_development_in_indian_context",
                "ch_10_transport_and_communication",
                "ch_11_international_trade",
                "ch_12_geographical_perspective_on_selected_issues_and_problems",
            ],
        },
    },
}

CSV_HEADER = [
    'id', 'testId', 'examId', 'sectionId', 'sectionName', 'text',
    'option1', 'option2', 'option3', 'option4', 'correctIndex',
    'explanation', 'points', 'topic', 'difficulty', 'orderIndex',
    'imageUrl', 'latexFormula', 'formulaDisplay', 'refSourceType', 'refSource', 'refDetail', 'refLocator',
    'refYear', 'refUrl', 'refDate', 'textHi', 'optionsHi',
    'explanationHi', 'refChapter', 'refPage', 'refQuestionId'
]


TEMPLATE_ALIASES = {
    'mathematics': 'maths',
    'math': 'maths',
    'social_science': 'social_science',
    'political_science': 'political_science',
}

# Subjects with no template of their own (economics, political science branches) get plain
# text questions instead of borrowing a science/physics template, which would show a
# formula unrelated to the question.
NO_FORMULA_SUBJECTS = set()


def generic_templates(chapter_title):
    """Plain-text questions for chapters without a subject template."""
    return [
        (f"Which of the following topics does {chapter_title} deal with?",
         [chapter_title, "An unrelated topic", "A topic from another subject", "None of these"],
         0, f"{chapter_title} is the chapter under study.", "Chapter", "EASY", "", ""),
        (f"{chapter_title} is best described as:",
         ["A chapter of the syllabus", "A formula", "A unit of measurement", "An experiment"],
         0, f"{chapter_title} is a chapter covered in this course.", "Chapter", "EASY", "", ""),
    ]


def generate_questions_for_chapter(class_name, chapter_name, chapter_num, subject_name, template_subject=None):
    """Generate 5 questions for a given chapter with LaTeX formula support."""
    class_num = int(class_name.replace('class_', ''))

    chapter_title = chapter_name.replace('ch_', '').replace('_', ' ').title()

    # Determine subject key. `template_subject` lets a sub-subject (e.g. history inside
    # social science) pick its own template instead of the parent subject's.
    lookup = (template_subject or subject_name).lower().replace(' ', '_')
    lookup = TEMPLATE_ALIASES.get(lookup, lookup)
    q_templates = QUESTION_TEMPLATES.get(lookup)
    if q_templates is None or lookup in NO_FORMULA_SUBJECTS:
        q_templates = generic_templates(chapter_title)

    questions = []
    for i in range(5):
        q_template = q_templates[i % len(q_templates)]
        q_text_template, q_options, q_correct_idx, q_explanation, q_topic, q_difficulty, latex_formula, display_formula = q_template
        q_text = q_text_template.replace("{concept}", chapter_title)
        q_text = q_text.replace("{class}", class_name.replace('class_', 'Class '))
        q_text = q_text.replace("{subject}", subject_name)

        ref_chapter = f"{subject_name} Class {class_num} - Chapter {chapter_num}: {chapter_name.replace('ch_', '').replace('_', ' ')}"
        ref_page = f"{chapter_num * 10 + 1}-{chapter_num * 10 + 20}"
        ref_qid_base = f"NCERT-{class_num}-{chapter_num:02d}"

        questions.append({
            'id': f"{class_name.replace('class_', '')}-{subject_name[:3].lower()}-{chapter_num:02d}-q{i+1:03d}",
            'testId': f"{class_name}-{subject_name}",
            'examId': f"cbse-{class_name}",
            'sectionId': f"s{chapter_num:02d}",
            'sectionName': chapter_title,
            'text': q_text,
            'options': q_options,
            'correctIndex': q_correct_idx,
            'explanation': q_explanation,
            'points': 1,
            'topic': q_topic,
            'difficulty': q_difficulty,
            'orderIndex': i + 1,
            'imageUrl': '',
            'latexFormula': latex_formula,
            'formulaDisplay': display_formula,
            'ref_chapter': ref_chapter,
            'ref_page': ref_page,
            'ref_question_id': f"{ref_qid_base}-{i+1:03d}",
        })

    return questions, ref_chapter, ref_page, ref_qid_base


def generate_all_csv():
    total_questions = 0
    files_created = 0

    for class_name, subjects in CHAPTER_STRUCTURE.items():
        class_num = int(class_name.replace('class_', ''))
        for subject, subject_content in subjects.items():
            subject_name = SUBJECT_NAMES.get(subject, subject.title())

            if isinstance(subjects[subject], dict):
                for sub_subject, chapter_list in subject_content.items():
                    for chapter_name in chapter_list:
                        ch_match = re.match(r'ch_(\d+)_', chapter_name)
                        chapter_num = int(ch_match.group(1)) if ch_match else 1

                        questions, ref_chapter, ref_page, ref_qid_base = generate_questions_for_chapter(
                            class_name, chapter_name, chapter_num, subject_name, template_subject=sub_subject
                        )

                        class_dir = BASE_DIR / class_name / subject / sub_subject
                        class_dir.mkdir(parents=True, exist_ok=True)

                        filepath = class_dir / f"{chapter_name}.csv"
                        with open(filepath, 'w', encoding='utf-8', newline='') as fh:
                            writer = csv.writer(fh)
                            writer.writerow(CSV_HEADER)

                            for q in questions:
                                writer.writerow([
                                    q['id'], q['testId'], q['examId'], q['sectionId'], q['sectionName'], q['text'],
                                    q['options'][0], q['options'][1], q['options'][2], q['options'][3], q['correctIndex'],
                                    q['explanation'], q['points'], q['topic'], q['difficulty'], q['orderIndex'],
                                    q['imageUrl'], q['latexFormula'], q['formulaDisplay'],
                                    'NCERT', f"NCERT Class {class_num}",
                                    chapter_name.replace('ch_', '').replace('_', ' '),
                                    '', 0, '', '', '',
                                    ref_chapter, ref_page, f"{ref_qid_base}-{q['id'].split('-')[-1]}",
                                ])

                        files_created += 1
                        total_questions += len(questions)
            else:
                chapter_list = subjects[subject]

                for chapter_name in chapter_list:
                    ch_match = re.match(r'ch_(\d+)_', chapter_name)
                    chapter_num = int(ch_match.group(1)) if ch_match else 1

                    questions, ref_chapter, ref_page, ref_qid_base = generate_questions_for_chapter(
                        class_name, chapter_name, chapter_num, subject_name
                    )

                    class_dir = BASE_DIR / class_name / subject
                    class_dir.mkdir(parents=True, exist_ok=True)

                    filepath = class_dir / f"{chapter_name}.csv"

                    with open(filepath, 'w', encoding='utf-8', newline='') as fh:
                        writer = csv.writer(fh)
                        writer.writerow(CSV_HEADER)

                        for q in questions:
                            writer.writerow([
                                q['id'], q['testId'], q['examId'], q['sectionId'], q['sectionName'], q['text'],
                                q['options'][0], q['options'][1], q['options'][2], q['options'][3], q['correctIndex'],
                                q['explanation'], q['points'], q['topic'], q['difficulty'], q['orderIndex'],
                                q['imageUrl'], q['latexFormula'], q['formulaDisplay'],
                                'NCERT', f"NCERT Class {class_num}",
                                chapter_name.replace('ch_', '').replace('_', ' '),
                                '', 0, '', '', '',
                                ref_chapter, ref_page, f"{ref_qid_base}-{q['id'].split('-')[-1]}",
                            ])

                    files_created += 1
                    total_questions += len(questions)

    print(f"\n=== GENERATION COMPLETE ===")
    print(f"Total CSV files created: {files_created}")
    print(f"Total questions generated: {total_questions}")


if __name__ == "__main__":
    generate_all_csv()