-- V3: Seed starter badges, courses, levels, lessons, and quiz assessments

INSERT INTO badges (code, name, description, icon_url) VALUES
('FIRST_STEP', 'First Step', 'Completed your first CodeQuest lesson.', NULL),
('QUIZ_ACE', 'Quiz Ace', 'Passed a level assessment with 80% or higher.', NULL),
('LEVEL_UP_2', 'Rising Coder', 'Reached Level 2 by earning 250 XP.', NULL),
('STREAK_3', 'Consistent Learner', 'Maintained a 3-day learning streak.', NULL);

INSERT INTO courses (id, title, description, language, difficulty, is_published, sort_order) VALUES
(1, 'Python Foundations', 'Learn variables, control flow, loops, and functions in Python from scratch.', 'PYTHON', 'BEGINNER', TRUE, 1),
(2, 'Java Foundations', 'Master Java types, classes, conditionals, and loops with strong OOP fundamentals.', 'JAVA', 'BEGINNER', TRUE, 2),
(3, 'Python Data Structures & OOP', 'Lists, dictionaries, comprehensions, and object-oriented Python design.', 'PYTHON', 'INTERMEDIATE', TRUE, 3);

INSERT INTO levels (id, course_id, title, level_number, xp_reward) VALUES
(1, 1, 'Level 1: Variables & Types', 1, 100),
(2, 1, 'Level 2: Control Flow & Loops', 2, 150),
(3, 2, 'Level 1: Java Basics & Main Method', 1, 100),
(4, 3, 'Level 1: Lists & Dictionaries', 1, 150);

INSERT INTO lessons (id, level_id, title, markdown_content, duration_seconds, sort_order) VALUES
(1, 1, 'Variables and Dynamic Typing', '# Variables in Python\n\nIn Python, variables store values without explicit type declarations:\n\n```python\nname = "Ada"\nage = 21\nis_active = True\nprint(f"{name} is {age}")\n```\n\nPython determines the type at runtime (`str`, `int`, `bool`).', 240, 1),
(2, 1, 'Input, Output & Type Casting', '# Converting Types\n\nUse `int()`, `float()`, and `str()` to convert values safely:\n\n```python\nscore = int("95")\nprint("Score:", score + 5)\n```', 210, 2),
(3, 2, 'For Loops and Range', '# Repeating Work with for Loops\n\n```python\nfor i in range(1, 6):\n    print("Step", i)\n```\n\n`range(1, 6)` produces `1, 2, 3, 4, 5` (the stop value is exclusive).', 300, 1),
(4, 3, 'Your First Java Program', '# Hello Java 17\n\nJava is statically typed and runs inside classes:\n\n```java\npublic class Main {\n    public static void main(String[] args) {\n        String language = "Java";\n        System.out.println("Welcome to " + language);\n    }\n}\n```', 260, 1),
(5, 4, 'Dictionaries and Lookup Speed', '# Python Dictionaries\n\nDictionaries map keys to values in O(1) average time:\n\n```python\nscores = {"ada": 98, "grace": 99}\nprint(scores.get("ada", 0))\n```', 280, 1);

INSERT INTO assessments (id, level_id, title, assessment_type, passing_score, xp_reward) VALUES
(1, 1, 'Python Variables Checkpoint', 'QUIZ', 70, 150),
(2, 3, 'Java Basics Checkpoint', 'QUIZ', 70, 150);

INSERT INTO questions (id, assessment_id, question_type, prompt, options_json, correct_answer, explanation) VALUES
(1, 1, 'MCQ', 'Which function converts the string "42" into an integer in Python?', '["str(\"42\")", "int(\"42\")", "float(\"42\")", "num(\"42\")"]', 'int("42")', 'int() parses a numeric string into an integer.'),
(2, 1, 'MCQ', 'What is the output type of x = 10 in Python?', '["str", "float", "int", "bool"]', 'int', 'Whole numbers without decimals are of type int.'),
(3, 2, 'MCQ', 'Which method is the entry point of a standard Java application?', '["start()", "run()", "public static void main(String[] args)", "init()"]', 'public static void main(String[] args)', 'The JVM always invokes public static void main(String[] args).');
