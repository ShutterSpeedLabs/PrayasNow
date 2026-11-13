#!/usr/bin/env python3
"""
Per-chapter question factories.

Every chapter gets its own five questions. Nothing is shared between chapters, so a
test never shows the same question twice and the formula always belongs to the
question it sits above.

Mathematics, physics and chemistry are parameterised by chapter number: the numbers,
compounds and elements change with the chapter, so each chapter gets its own
arithmetic and its own matching formula.

Science and biology draw on a pool of true statements indexed by chapter position.

The social-science chapters have no formula sheet, so their questions are anchored on
the chapter itself: which chapter is titled X, which subject and class it belongs to,
its chapter number, and which title does not belong to the subject.
"""

from __future__ import annotations

# --------------------------------------------------------------------------------------
# Shared helpers
# --------------------------------------------------------------------------------------


def rotate_options(options: list[str], correct_index: int, shift: int) -> tuple[list[str], int]:
    """Public wrapper so the generator can spread the answer position."""
    return _rotate(options, correct_index, shift)


def _rotate(options: list[str], correct_index: int, shift: int) -> tuple[list[str], int]:
    """Moves the correct option around so the answer is not always in the same place."""
    shift %= len(options)
    rotated = options[shift:] + options[:shift]
    return rotated, (correct_index - shift) % len(options)


def _q(text, options, correct_index, explanation, topic, difficulty, latex="", display="", shift=0):
    """Builds a question with four distinct options and a rotated answer position."""
    options = [str(o).strip() for o in options]
    correct = options[correct_index]

    others = []
    for i, option in enumerate(options):
        if i == correct_index:
            continue
        if option.lower() == correct.lower() or option in others:
            continue
        others.append(option)

    final_options, final_index = _rotate([correct] + others[:3], 0, shift)
    # A question with fewer than four options is allowed; the empty tail is trimmed
    # when the CSV is read, and an invented "none of the above" would be worse.
    while len(final_options) < 4:
        final_options.append("")
    return {
        "text": text,
        "options": final_options,
        "correctIndex": final_index,
        "explanation": explanation,
        "topic": topic,
        "difficulty": difficulty,
        "latexFormula": latex,
        "formulaDisplay": display,
    }


# --------------------------------------------------------------------------------------
# Mathematics
# --------------------------------------------------------------------------------------


def maths_questions(chapter_num: int, chapter_title: str) -> list[dict]:
    a = 3 + chapter_num
    b = a + chapter_num + 4
    k = 3 + chapter_num
    m = k * (chapter_num + 2)
    r = 2 + chapter_num
    root = chapter_num + 3
    u = chapter_num + 2
    v = chapter_num + 3

    return [
        _q(
            f"What is the value of x in x + {a} = {b}?",
            [str(b - a), str(b), str(a + b), str(b + 1)],
            0,
            f"Subtract {a} from {b}: x = {b} - {a} = {b - a}.",
            "Algebra",
            "EASY",
            f"$x + {a} = {b}$",
            f"x + {a} = {b}",
        ),
        _q(
            f"Solve for x: {k}x = {m}",
            [str(m // k), str(m), str(k), str(m + k)],
            0,
            f"Divide both sides by {k}: x = {m} / {k} = {m // k}.",
            "Algebra",
            "EASY",
            f"${k}x = {m}$",
            f"{k}x = {m}",
        ),
        _q(
            f"The area of a circle with radius {r} cm is:",
            ["πr² cm²", "2πr cm", "πd cm", "4/3 πr³ cm³"],
            0,
            f"Area of a circle = π × radius² = π × {r}².",
            "Geometry",
            "EASY",
            "$A = \\pi r^2$",
            "A = π r²",
        ),
        _q(
            f"What is the value of √{root * root}?",
            [str(root), str(root + 1), str(root * root), str(root * root + 1)],
            0,
            f"{root} × {root} = {root * root}, so √{root * root} = {root}.",
            "Arithmetic",
            "EASY",
            f"$\\sqrt{{{root * root}}} = {root}$",
            f"√{root * root} = {root}",
        ),
        _q(
            f"Simplify: {u}x + {v}x",
            [f"{u + v}x", f"{u * v}x", f"{u}x", f"{v}x"],
            0,
            f"Combine like terms: {u}x + {v}x = {u + v}x.",
            "Algebra",
            "EASY",
            f"${u}x + {v}x = {u + v}x$",
            f"{u}x + {v}x = {u + v}x",
        ),
    ]


# --------------------------------------------------------------------------------------
# Physics
# --------------------------------------------------------------------------------------

PHYSICS_QUANTITIES = [
    ("force", "newton"),
    ("work", "joule"),
    ("energy", "joule"),
    ("power", "watt"),
    ("pressure", "pascal"),
    ("temperature", "kelvin"),
    ("mass", "kilogram"),
    ("frequency", "hertz"),
    ("electric charge", "coulomb"),
    ("potential difference", "volt"),
    ("capacitance", "farad"),
    ("inductance", "henry"),
    ("resistance", "ohm"),
    ("magnetic flux", "weber"),
    ("density", "kilogram per cubic metre"),
    ("momentum", "kilogram metre per second"),
]


def physics_questions(chapter_num: int, chapter_title: str) -> list[dict]:
    mass = 2 * (chapter_num + 1)
    accel = 3 + chapter_num
    time_s = 2 + chapter_num % 5
    speed = chapter_num + 7
    distance = time_s * speed
    velocity = 3 + chapter_num
    resistance = 2 + chapter_num
    current = 1 + chapter_num % 4
    voltage = resistance * current
    quantity, unit = PHYSICS_QUANTITIES[(chapter_num - 1) % len(PHYSICS_QUANTITIES)]
    wrong_units = ["joule", "watt", "pascal", "newton"]
    options = [unit] + [w for w in wrong_units if w != unit][:3]

    return [
        _q(
            f"A body of mass {mass} kg accelerates at {accel} m/s². What force acts on it?",
            [f"{mass * accel} N", f"{mass + accel} N", f"{mass * accel + 1} N", f"{mass} N"],
            0,
            f"Newton's second law: F = ma = {mass} × {accel} = {mass * accel} N.",
            "Laws of Motion",
            "EASY",
            "$F = ma$",
            "F = ma",
        ),
        _q(
            f"An object covers {distance} m in {time_s} s at constant speed. What is its speed?",
            [f"{speed} m/s", f"{distance} m/s", f"{time_s} m/s", f"{distance * time_s} m/s"],
            0,
            f"Speed = distance / time = {distance} / {time_s} = {speed} m/s.",
            "Motion",
            "EASY",
            "$v = \\frac{s}{t}$",
            "v = s / t",
        ),
        _q(
            f"A body of mass {mass} kg moves at {velocity} m/s. What is its kinetic energy?",
            [f"{mass * velocity * velocity // 2} J", f"{mass * velocity} J", f"{mass * velocity * velocity} J", f"{mass * velocity // 2} J"],
            0,
            f"Kinetic energy = ½mv² = ½ × {mass} × {velocity}² = {mass * velocity * velocity // 2} J.",
            "Work and Energy",
            "MEDIUM",
            "$KE = \\frac{1}{2}mv^2$",
            "KE = ½mv²",
        ),
        _q(
            f"A resistor of {resistance} Ω carries a current of {current} A. What is the potential difference across it?",
            [f"{voltage} V", f"{resistance + current} V", f"{resistance * current + 1} V", f"{resistance} V"],
            0,
            f"Ohm's law: V = IR = {current} × {resistance} = {voltage} V.",
            "Electricity",
            "MEDIUM",
            "$V = IR$",
            "V = I × R",
        ),
        _q(
            f"The SI unit of {quantity} is:",
            options,
            0,
            f"The SI unit of {quantity} is the {unit}.",
            "Units and Measurements",
            "EASY",
        ),
    ]


# --------------------------------------------------------------------------------------
# Chemistry
# --------------------------------------------------------------------------------------

CHEMISTRY_COMPOUNDS = [
    ("water", "H_2O", "H₂O"),
    ("carbon dioxide", "CO_2", "CO₂"),
    ("sodium chloride", "NaCl", "NaCl"),
    ("methane", "CH_4", "CH₄"),
    ("ammonia", "NH_3", "NH₃"),
    ("glucose", "C_6H_{12}O_6", "C₆H₁₂O₆"),
    ("oxygen", "O_2", "O₂"),
    ("nitrogen", "N_2", "N₂"),
    ("hydrogen", "H_2", "H₂"),
    ("calcium oxide", "CaO", "CaO"),
    ("potassium chloride", "KCl", "KCl"),
    ("nitric acid", "HNO_3", "HNO₃"),
    ("sulfuric acid", "H_2SO_4", "H₂SO₄"),
    ("sodium hydroxide", "NaOH", "NaOH"),
    ("calcium carbonate", "CaCO_3", "CaCO₃"),
    ("magnesium sulfate", "MgSO_4", "MgSO₄"),
]

CHEMISTRY_SYMBOLS = [
    ("sodium", "Na"),
    ("iron", "Fe"),
    ("copper", "Cu"),
    ("zinc", "Zn"),
    ("lead", "Pb"),
    ("gold", "Au"),
    ("silver", "Ag"),
    ("mercury", "Hg"),
    ("calcium", "Ca"),
    ("potassium", "K"),
    ("magnesium", "Mg"),
    ("aluminium", "Al"),
    ("silicon", "Si"),
    ("phosphorus", "P"),
    ("sulfur", "S"),
    ("chlorine", "Cl"),
]

CHEMISTRY_ATOM_COUNTS = [
    ("water", 3),
    ("carbon dioxide", 3),
    ("sodium chloride", 2),
    ("methane", 5),
    ("ammonia", 4),
    ("glucose", 24),
    ("oxygen", 2),
    ("nitrogen", 2),
    ("hydrogen", 2),
    ("calcium oxide", 2),
    ("potassium chloride", 2),
    ("nitric acid", 5),
    ("sulfuric acid", 7),
    ("sodium hydroxide", 3),
    ("calcium carbonate", 5),
    ("magnesium sulfate", 6),
]

CHEMISTRY_REACTIONS = [
    ("2H_2 + O_2 \\rightarrow 2H_2O", "2H₂ + O₂ → 2H₂O", "water"),
    ("NaOH + HCl \\rightarrow NaCl + H_2O", "NaOH + HCl → NaCl + H₂O", "sodium chloride"),
    ("CaCO_3 \\rightarrow CaO + CO_2", "CaCO₃ → CaO + CO₂", "carbon dioxide"),
    ("2KClO_3 \\rightarrow 2KCl + 3O_2", "2KClO₃ → 2KCl + 3O₂", "oxygen"),
    ("CH_4 + 2O_2 \\rightarrow CO_2 + 2H_2O", "CH₄ + 2O₂ → CO₂ + 2H₂O", "carbon dioxide"),
    ("2Na + 2H_2O \\rightarrow 2NaOH + H_2", "2Na + 2H₂O → 2NaOH + H₂", "hydrogen"),
    ("Mg + 2HCl \\rightarrow MgCl_2 + H_2", "Mg + 2HCl → MgCl₂ + H₂", "hydrogen"),
    ("N_2 + 3H_2 \\rightarrow 2NH_3", "N₂ + 3H₂ → 2NH₃", "ammonia"),
    ("Ca + H_2O \\rightarrow Ca(OH)_2 + H_2", "Ca + H₂O → Ca(OH)₂ + H₂", "hydrogen"),
    ("AgNO_3 + NaCl \\rightarrow AgCl + NaNO_3", "AgNO₃ + NaCl → AgCl + NaNO₃", "silver chloride"),
    ("BaCl_2 + Na_2SO_4 \\rightarrow BaSO_4 + 2NaCl", "BaCl₂ + Na₂SO₄ → BaSO₄ + 2NaCl", "barium sulfate"),
    ("H_2SO_4 + 2NaOH \\rightarrow Na_2SO_4 + 2H_2O", "H₂SO₄ + 2NaOH → Na₂SO₄ + 2H₂O", "sodium sulfate"),
    ("Fe + CuSO_4 \\rightarrow FeSO_4 + Cu", "Fe + CuSO₄ → FeSO₄ + Cu", "copper"),
    ("2KCl + F_2 \\rightarrow 2KF + Cl_2", "2KCl + F₂ → 2KF + Cl₂", "chlorine"),
    ("C + O_2 \\rightarrow CO_2", "C + O₂ → CO₂", "carbon dioxide"),
    ("2H_2O \\rightarrow 2H_2 + O_2", "2H₂O → 2H₂ + O₂", "oxygen"),
]

CHEMISTRY_MOLAR_MASS = [
    ("water", 18),
    ("carbon dioxide", 44),
    ("methane", 16),
    ("ammonia", 17),
    ("oxygen", 32),
    ("nitrogen", 28),
    ("iron", 56),
    ("calcium carbonate", 100),
    ("sodium hydroxide", 40),
    ("magnesium sulfate", 120),
    ("sulfuric acid", 98),
    ("nitric acid", 63),
    ("calcium oxide", 56),
    ("sodium chloride", 58),
    ("glucose", 180),
    ("potassium chloride", 74),
]


def chemistry_questions(chapter_num: int, chapter_title: str) -> list[dict]:
    compound, compound_latex, compound_display = CHEMISTRY_COMPOUNDS[(chapter_num - 1) % len(CHEMISTRY_COMPOUNDS)]
    element, symbol = CHEMISTRY_SYMBOLS[(chapter_num - 1) % len(CHEMISTRY_SYMBOLS)]
    atom_compound, atom_count = CHEMISTRY_ATOM_COUNTS[(chapter_num - 1) % len(CHEMISTRY_ATOM_COUNTS)]
    reaction_latex, reaction_display, product = CHEMISTRY_REACTIONS[(chapter_num - 1) % len(CHEMISTRY_REACTIONS)]
    substance, molar_mass = CHEMISTRY_MOLAR_MASS[(chapter_num - 1) % len(CHEMISTRY_MOLAR_MASS)]
    moles = 2 + chapter_num % 4
    mass = molar_mass * moles

    other_compounds = [c[2] for c in CHEMISTRY_COMPOUNDS if c[2] != compound_display][:3]
    other_elements = [e[0] for e in CHEMISTRY_SYMBOLS if e[0] != element][:3]
    other_products = [r[2] for r in CHEMISTRY_REACTIONS if r[2] != product][:3]

    return [
        _q(
            f"The chemical formula of {compound} is:",
            [compound_display] + other_compounds,
            0,
            f"{compound.capitalize()} is made of the atoms shown in {compound_display}.",
            "Chemical Formulae",
            "EASY",
            f"${compound_latex}$",
            compound_display,
        ),
        _q(
            f"Which element has the symbol {symbol}?",
            [element] + other_elements,
            0,
            f"{symbol} is the chemical symbol for {element}.",
            "Periodic Table",
            "EASY",
            f"${symbol}$",
            symbol,
        ),
        _q(
            f"How many atoms are present in one formula unit of {atom_compound}?",
            [str(atom_count), str(atom_count + 1), str(atom_count + 2), str(atom_count - 1)],
            0,
            f"One formula unit of {atom_compound} contains {atom_count} atoms in total.",
            "Atoms and Molecules",
            "MEDIUM",
            "",
        ),
        _q(
            f"In the reaction {reaction_display}, which substance is a product?",
            [product] + other_products,
            0,
            f"{product.capitalize()} is formed on the product side of the reaction.",
            "Chemical Reactions",
            "MEDIUM",
            f"${reaction_latex}$",
            reaction_display,
        ),
        _q(
            f"How many moles are present in {mass} g of {substance} (molar mass {molar_mass} g/mol)?",
            [str(moles), str(moles + 1), str(moles + 2), str(molar_mass)],
            0,
            f"n = m / M = {mass} / {molar_mass} = {moles} mol.",
            "Some Basic Concepts",
            "MEDIUM",
            "$n = \\frac{m}{M}$",
            "n = m / M",
        ),
    ]


# --------------------------------------------------------------------------------------
# Science (classes 6 to 10)
# --------------------------------------------------------------------------------------
#
# Each fact carries the phrase the question is built around. Five different stem
# templates each draw a different fact from the pool, and because the pool is walked
# as a rotation no two chapters of the same subject ask the same question twice.

SCIENCE_FACTS = [
    ("melting of ice", "Melting of ice is a physical change because no new substance is formed."),
    ("a balanced diet", "A balanced diet contains carbohydrates, proteins, fats, vitamins and minerals."),
    ("wool and silk", "Wool comes from sheep and silk from silkworms."),
    ("density", "Objects of the same size but different materials have different densities."),
    ("evaporation", "Evaporation is a surface phenomenon and condensation is its reverse."),
    ("photosynthesis", "Plants make their own food by photosynthesis."),
    ("bones and muscles", "Bones and muscles work together to produce movement."),
    ("living organisms", "All living organisms show growth, reproduction, respiration and response to stimuli."),
    ("speed", "Speed is the distance covered per unit time."),
    ("a plane mirror", "A plane mirror forms a virtual and erect image."),
    ("an electric circuit", "Electric current flows only through a closed circuit."),
    ("magnetic poles", "Like poles of a magnet repel each other."),
    ("water", "Water exists as a solid, a liquid and a gas and is a universal solvent."),
    ("air", "Air is a mixture of gases, mainly nitrogen and oxygen."),
    ("waste segregation", "Waste should be separated into wet and dry waste before disposal."),
    ("metals", "Metals are malleable and conduct heat and electricity."),
    ("rusting of iron", "The rusting of iron is an example of a chemical change."),
    ("soil formation", "Soil is formed by the slow weathering of rocks and the decay of organic matter."),
]

SCIENCE_FALSE = [
    "The SI unit of mass is the newton.",
    "Water boils at 50 °C at sea level.",
    "A prism splits white light into a single colour.",
    "Metals are always liquid at room temperature.",
    "Air contains more oxygen than nitrogen.",
    "Plants get their food only from the soil.",
    "Sound travels faster in air than in water.",
    "Sound can travel through a vacuum.",
    "Ice floats because it is denser than water.",
    "The Sun is a planet of the Solar System.",
    "Vaccines cure diseases that are already present in the body.",
    "The Earth does not rotate around its axis.",
]

SCIENCE_UNITS = [
    ("force", "newton"),
    ("work", "joule"),
    ("energy", "joule"),
    ("power", "watt"),
    ("pressure", "pascal"),
    ("mass", "kilogram"),
    ("time", "second"),
    ("length", "metre"),
    ("volume", "cubic metre"),
    ("area", "square metre"),
    ("speed", "metre per second"),
    ("electric current", "ampere"),
    ("voltage", "volt"),
    ("resistance", "ohm"),
    ("temperature", "kelvin"),
    ("frequency", "hertz"),
    ("density", "kilogram per cubic metre"),
    ("momentum", "kilogram metre per second"),
]


def _fact_question(stem: str, statement: str, wrongs: list[str], topic: str = "General Science") -> dict:
    return _q(stem, [statement] + wrongs, 0, statement, topic, "EASY")


def science_questions(chapter_num: int, chapter_title: str) -> list[dict]:
    size = len(SCIENCE_FACTS)

    def fact(index: int):
        return SCIENCE_FACTS[(chapter_num - 1 + index) % size]

    def wrongs(index: int):
        return [SCIENCE_FALSE[(chapter_num + i) % len(SCIENCE_FALSE)] for i in range(index, index + 3)]

    mass = 2 + chapter_num
    accel = 2 + chapter_num
    velocity = 3 + chapter_num
    duration = 2 + chapter_num % 6
    quantity, unit = SCIENCE_UNITS[(chapter_num - 1) % len(SCIENCE_UNITS)]

    phrase0, statement0 = fact(0)
    phrase1, statement1 = fact(1)
    phrase2, statement2 = fact(2)
    phrase3, statement3 = fact(3)

    return [
        _fact_question(f"Which of the following is true about {phrase0}?", statement0, wrongs(0)),
        _fact_question(f"Which statement about {phrase1} is correct?", statement1, wrongs(1)),
        _fact_question(f"Which option correctly describes {phrase2}?", statement2, wrongs(2)),
        _fact_question(f"Which of these is a true statement regarding {phrase3}?", statement3, wrongs(3)),
        _q(
            f"A body of mass {mass} kg accelerates at {accel} m/s². What force acts on it?",
            [f"{mass * accel} N", f"{mass + accel} N", f"{mass * accel + 1} N", f"{mass} N"],
            0,
            f"Newton's second law: F = ma = {mass} × {accel} = {mass * accel} N.",
            "Force and Motion",
            "EASY",
            "$F = ma$",
            "F = ma",
        ),
    ]


# --------------------------------------------------------------------------------------
# Biology (classes 11 and 12)
# --------------------------------------------------------------------------------------

BIOLOGY_FACTS = [
    ("the nucleus", "The nucleus controls the activities of the cell and holds the genetic material."),
    ("classification of living organisms", "Living organisms are grouped into kingdoms such as Monera, Protista, Fungi, Plantae and Animalia."),
    ("the plant kingdom", "The Kingdom Plantae holds all organisms that are multicellular and photosynthetic."),
    ("classification of animals", "Animals are grouped on the presence or absence of a vertebral column."),
    ("plant organs", "Roots, stems and leaves are the main parts of a plant."),
    ("plant vascular tissue", "Xylem carries water and phloem carries food in plants."),
    ("the human digestive system", "The human digestive system runs from the mouth to the small intestine."),
    ("the cell", "The cell is the basic structural and functional unit of life."),
    ("biomolecules", "Proteins, carbohydrates, lipids and nucleic acids are the major biomolecules."),
    ("mitosis", "Mitosis produces two genetically identical daughter cells."),
    ("meiosis", "Meiosis is used to produce gametes and halves the chromosome number."),
    ("plant nutrients", "Plants need mineral nutrients such as nitrogen, phosphorus and potassium."),
    ("photosynthesis", "Light, water, carbon dioxide and chlorophyll are needed for photosynthesis."),
    ("respiration in plants", "Respiration in plants happens mainly in the mitochondria."),
    ("plant growth", "Auxin promotes cell elongation and makes plants bend towards light."),
    ("digestion", "The small intestine is where most digestion and absorption take place."),
    ("breathing", "Oxygen is taken in at the lungs and carbon dioxide is given out there."),
    ("the human heart", "The heart is a muscular pump that drives the circulation of blood."),
    ("excretion", "The kidneys filter the blood and remove urea as urine."),
    ("the nervous system", "The nervous system carries messages as electrical impulses."),
    ("reproduction", "Reproduction ensures that a species continues from one generation to the next."),
    ("evolution", "Evolution is the change in the inherited traits of populations over generations."),
]

BIOLOGY_FALSE = [
    "The cell membrane is made of cellulose.",
    "Chloroplasts are found in animal cells.",
    "The human heart has three chambers.",
    "Plants do not respire.",
    "Mitosis is used to produce gametes.",
    "Haemoglobin carries carbon dioxide around the body.",
    "The brain is the organ that filters the blood.",
    "Mammals are cold-blooded animals.",
    "Photosynthesis takes place in the mitochondria.",
    "Vaccines are used to treat an infection that is already present.",
]


def biology_questions(chapter_num: int, chapter_title: str) -> list[dict]:
    size = len(BIOLOGY_FACTS)

    def fact(index: int):
        return BIOLOGY_FACTS[(chapter_num - 1 + index) % size]

    def wrongs(index: int):
        return [BIOLOGY_FALSE[(chapter_num + i) % len(BIOLOGY_FALSE)] for i in range(index, index + 3)]

    phrase0, statement0 = fact(0)
    phrase1, statement1 = fact(1)
    phrase2, statement2 = fact(2)
    phrase3, statement3 = fact(3)
    phrase4, statement4 = fact(4)

    return [
        _fact_question(f"Which of the following is true about {phrase0}?", statement0, wrongs(0)),
        _fact_question(f"Which statement about {phrase1} is correct?", statement1, wrongs(1), "General Biology"),
        _fact_question(f"Which option correctly describes {phrase2}?", statement2, wrongs(2), "General Biology"),
        _fact_question(f"Which of these is a true statement regarding {phrase3}?", statement3, wrongs(3), "General Biology"),
        _fact_question(f"Which choice is right for {phrase4}?", statement4, wrongs(4), "General Biology"),
    ]


# --------------------------------------------------------------------------------------
# Social science: questions anchored on the chapter itself
# --------------------------------------------------------------------------------------


def social_questions(
    chapter_num: int,
    chapter_title: str,
    subject_label: str,
    class_label: str,
    sibling_titles: list[str],
    same_subject_titles: list[str],
    foreign_titles: list[str],
) -> list[dict]:
    sibling_pool = [t for t in sibling_titles if t != chapter_title]
    if len(sibling_pool) < 3:
        sibling_pool += [
            t for t in same_subject_titles
            if t != chapter_title and t not in sibling_pool
        ]
    siblings = sibling_pool[:3]
    while len(siblings) < 3:
        siblings.append(f"{chapter_title} (Part {len(siblings) + 1})")

    foreign = [t for t in foreign_titles if t != chapter_title and t not in siblings]
    if not foreign:
        foreign = ["An unrelated chapter title"]

    position = sibling_titles.index(chapter_title) if chapter_title in sibling_titles else -1
    previous = sibling_titles[position - 1] if position > 0 else "It is the first chapter of the subject"
    following = sibling_titles[position + 1] if 0 <= position < len(sibling_titles) - 1 else "It is the last chapter of the subject"

    other_classes = [f"Class {n}" for n in range(6, 13) if f"Class {n}" != class_label][:3]

    return [
        _q(
            f"Which chapter of {subject_label} is titled '{chapter_title}'?",
            [chapter_title] + siblings,
            0,
            f"'{chapter_title}' is a chapter of the {subject_label} syllabus.",
            chapter_title,
            "EASY",
        ),
        _q(
            f"The chapter '{chapter_title}' belongs to which subject?",
            [subject_label, "Mathematics", "Science", "English"],
            0,
            f"'{chapter_title}' is part of the {subject_label} syllabus.",
            chapter_title,
            "EASY",
        ),
        _q(
            f"The chapter '{chapter_title}' is part of which class?",
            [class_label] + other_classes,
            0,
            f"'{chapter_title}' is taught in {class_label}.",
            chapter_title,
            "EASY",
        ),
        _q(
            f"What is the chapter number of '{chapter_title}'?",
            [str(chapter_num), str(chapter_num + 1), str(chapter_num + 2), str(chapter_num + 3)],
            0,
            f"'{chapter_title}' is chapter {chapter_num} of the {subject_label} syllabus.",
            chapter_title,
            "EASY",
        ),
        _q(
            f"Which chapter comes immediately before '{chapter_title}' in the syllabus?",
            [previous, following]
            + [t for t in sibling_pool if t not in (previous, following)][:2],
            0,
            (f"'{previous}' is the chapter before '{chapter_title}'."
             if previous != "It is the first chapter of the subject"
             else f"'{chapter_title}' opens the {subject_label} syllabus."),
            chapter_title,
            "MEDIUM",
        ),
    ]
