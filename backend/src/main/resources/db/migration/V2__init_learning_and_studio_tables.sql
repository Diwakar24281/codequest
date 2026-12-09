-- V2: Relational Foundation for Courses, Gamification, AI Studio, Source References & Tutor
-- Note: Large media files are NEVER stored in MySQL; only metadata and object storage URLs.

CREATE TABLE courses (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    description TEXT NOT NULL,
    language VARCHAR(32) NOT NULL,
    difficulty VARCHAR(32) NOT NULL,
    is_published BOOLEAN NOT NULL DEFAULT FALSE,
    sort_order INT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE levels (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    course_id BIGINT NOT NULL,
    title VARCHAR(200) NOT NULL,
    level_number INT NOT NULL,
    xp_reward INT NOT NULL DEFAULT 100,
    CONSTRAINT fk_levels_course FOREIGN KEY (course_id) REFERENCES courses(id) ON DELETE CASCADE
);

CREATE TABLE lessons (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    level_id BIGINT NOT NULL,
    title VARCHAR(200) NOT NULL,
    markdown_content LONGTEXT NULL,
    instructor_timeline_json LONGTEXT NULL,
    audio_url VARCHAR(500) NULL,
    duration_seconds INT NOT NULL DEFAULT 0,
    sort_order INT NOT NULL DEFAULT 0,
    CONSTRAINT fk_lessons_level FOREIGN KEY (level_id) REFERENCES levels(id) ON DELETE CASCADE
);

CREATE TABLE assessments (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    level_id BIGINT NOT NULL,
    title VARCHAR(200) NOT NULL,
    assessment_type VARCHAR(32) NOT NULL,
    passing_score INT NOT NULL DEFAULT 70,
    xp_reward INT NOT NULL DEFAULT 150,
    CONSTRAINT fk_assessments_level FOREIGN KEY (level_id) REFERENCES levels(id) ON DELETE CASCADE
);

CREATE TABLE questions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    assessment_id BIGINT NOT NULL,
    question_type VARCHAR(32) NOT NULL,
    prompt TEXT NOT NULL,
    options_json TEXT NULL,
    correct_answer TEXT NULL,
    test_cases_json TEXT NULL,
    explanation TEXT NULL,
    CONSTRAINT fk_questions_assessment FOREIGN KEY (assessment_id) REFERENCES assessments(id) ON DELETE CASCADE
);

CREATE TABLE user_progress (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    lesson_id BIGINT NULL,
    assessment_id BIGINT NULL,
    status VARCHAR(32) NOT NULL DEFAULT 'NOT_STARTED',
    best_score INT NULL,
    completed_at TIMESTAMP NULL,
    CONSTRAINT fk_progress_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_progress_lesson FOREIGN KEY (lesson_id) REFERENCES lessons(id) ON DELETE CASCADE,
    CONSTRAINT fk_progress_assessment FOREIGN KEY (assessment_id) REFERENCES assessments(id) ON DELETE CASCADE
);

CREATE TABLE xp_transactions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    amount INT NOT NULL,
    reason VARCHAR(255) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_xp_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE badges (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    code VARCHAR(64) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(255) NOT NULL,
    icon_url VARCHAR(500) NULL
);

CREATE TABLE user_badges (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    badge_id BIGINT NOT NULL,
    earned_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_user_badges_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    CONSTRAINT fk_user_badges_badge FOREIGN KEY (badge_id) REFERENCES badges(id) ON DELETE CASCADE
);

CREATE TABLE studio_sources (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    source_type VARCHAR(32) NOT NULL,
    original_url_or_path VARCHAR(500) NULL,
    title VARCHAR(255) NOT NULL,
    extracted_transcript_json LONGTEXT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_studio_sources_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE generated_materials (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    source_id BIGINT NOT NULL,
    material_type VARCHAR(32) NOT NULL,
    title VARCHAR(255) NOT NULL,
    content_json LONGTEXT NOT NULL,
    media_url VARCHAR(500) NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_materials_source FOREIGN KEY (source_id) REFERENCES studio_sources(id) ON DELETE CASCADE
);

CREATE TABLE source_references (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    material_id BIGINT NOT NULL,
    section_label VARCHAR(120) NOT NULL,
    citation_span VARCHAR(120) NOT NULL,
    excerpt_text TEXT NOT NULL,
    CONSTRAINT fk_references_material FOREIGN KEY (material_id) REFERENCES generated_materials(id) ON DELETE CASCADE
);

CREATE TABLE tutor_conversations (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    lesson_id BIGINT NULL,
    material_id BIGINT NULL,
    title VARCHAR(200) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_tutor_conv_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);

CREATE TABLE tutor_messages (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    conversation_id BIGINT NOT NULL,
    sender VARCHAR(32) NOT NULL,
    message_text LONGTEXT NOT NULL,
    code_context TEXT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_tutor_msg_conv FOREIGN KEY (conversation_id) REFERENCES tutor_conversations(id) ON DELETE CASCADE
);

CREATE TABLE code_submissions (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    question_id BIGINT NULL,
    language VARCHAR(32) NOT NULL,
    source_code LONGTEXT NOT NULL,
    stdout TEXT NULL,
    stderr TEXT NULL,
    passed BOOLEAN NOT NULL DEFAULT FALSE,
    execution_ms INT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_submissions_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
);
