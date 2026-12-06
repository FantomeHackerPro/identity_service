-- Migration I9 : Création des 10 tables du module professional et seed des référentiels (PRD §8.1, AGENTS §2, DEC-PRO-01)

CREATE TABLE user_professional_profile (
    id UUID PRIMARY KEY,
    user_identity_id UUID NOT NULL UNIQUE REFERENCES user_identity (id),
    headline VARCHAR(160),
    summary VARCHAR(2000),
    years_of_experience INTEGER,
    city VARCHAR(120),
    country VARCHAR(120),
    presentation_preferences JSONB,
    visibility VARCHAR(20) NOT NULL DEFAULT 'PRIVATE',
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_user_prof_profile_years CHECK (
        years_of_experience IS NULL OR years_of_experience >= 0
    ),
    CONSTRAINT chk_user_prof_profile_visibility CHECK (
        visibility IN ('PRIVATE', 'ORGANIZATION', 'PROJECT')
    )
);

CREATE TABLE skill (
    id UUID PRIMARY KEY,
    code VARCHAR(80) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    category VARCHAR(80) NOT NULL,
    custom BOOLEAN NOT NULL DEFAULT FALSE,
    created_by_identity_id UUID REFERENCES user_identity (id),
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE user_skill (
    id UUID PRIMARY KEY,
    user_identity_id UUID NOT NULL REFERENCES user_identity (id),
    skill_id UUID NOT NULL REFERENCES skill (id),
    level VARCHAR(20) NOT NULL,
    years_of_experience INTEGER,
    visibility VARCHAR(20) NOT NULL DEFAULT 'PRIVATE',
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_user_skill_identity_skill UNIQUE (user_identity_id, skill_id),
    CONSTRAINT chk_user_skill_level CHECK (
        level IN ('BEGINNER', 'INTERMEDIATE', 'ADVANCED', 'EXPERT')
    ),
    CONSTRAINT chk_user_skill_years CHECK (
        years_of_experience IS NULL OR years_of_experience >= 0
    ),
    CONSTRAINT chk_user_skill_visibility CHECK (
        visibility IN ('PRIVATE', 'ORGANIZATION', 'PROJECT')
    )
);

CREATE INDEX idx_user_skill_identity_active
    ON user_skill (user_identity_id, deleted_at, archived);

CREATE TABLE user_professional_experience (
    id UUID PRIMARY KEY,
    user_identity_id UUID NOT NULL REFERENCES user_identity (id),
    employer VARCHAR(160) NOT NULL,
    job_title VARCHAR(160) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE,
    is_current_role BOOLEAN NOT NULL DEFAULT FALSE,
    description VARCHAR(2000),
    location VARCHAR(160),
    visibility VARCHAR(20) NOT NULL DEFAULT 'PRIVATE',
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_user_exp_dates CHECK (
        end_date IS NULL OR end_date >= start_date
    ),
    CONSTRAINT chk_user_exp_visibility CHECK (
        visibility IN ('PRIVATE', 'ORGANIZATION', 'PROJECT')
    )
);

CREATE INDEX idx_user_exp_identity_active
    ON user_professional_experience (user_identity_id, deleted_at, archived);

CREATE TABLE certification (
    id UUID PRIMARY KEY,
    user_identity_id UUID NOT NULL REFERENCES user_identity (id),
    name VARCHAR(160) NOT NULL,
    issuing_organization VARCHAR(160) NOT NULL,
    credential_reference VARCHAR(120),
    obtained_at DATE NOT NULL,
    expires_at DATE,
    verification_status VARCHAR(30) NOT NULL DEFAULT 'DECLARED',
    verified_at TIMESTAMPTZ,
    verified_by UUID REFERENCES user_identity (id),
    proof_file_id UUID,
    visibility VARCHAR(20) NOT NULL DEFAULT 'PRIVATE',
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_certification_dates CHECK (
        expires_at IS NULL OR expires_at >= obtained_at
    ),
    CONSTRAINT chk_certification_verification_status CHECK (
        verification_status IN ('DECLARED', 'PENDING_VERIFICATION', 'VERIFIED', 'REJECTED', 'EXPIRED')
    ),
    CONSTRAINT chk_certification_visibility CHECK (
        visibility IN ('PRIVATE', 'ORGANIZATION', 'PROJECT')
    )
);

CREATE INDEX idx_certification_identity_active
    ON certification (user_identity_id, deleted_at, archived);

CREATE TABLE user_education (
    id UUID PRIMARY KEY,
    user_identity_id UUID NOT NULL REFERENCES user_identity (id),
    institution VARCHAR(160) NOT NULL,
    degree VARCHAR(160) NOT NULL,
    field_of_study VARCHAR(160),
    start_date DATE NOT NULL,
    end_date DATE,
    status VARCHAR(20) NOT NULL,
    visibility VARCHAR(20) NOT NULL DEFAULT 'PRIVATE',
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_user_education_dates CHECK (
        end_date IS NULL OR end_date >= start_date
    ),
    CONSTRAINT chk_user_education_status CHECK (
        status IN ('COMPLETED', 'IN_PROGRESS', 'INCOMPLETE')
    ),
    CONSTRAINT chk_user_education_visibility CHECK (
        visibility IN ('PRIVATE', 'ORGANIZATION', 'PROJECT')
    )
);

CREATE INDEX idx_user_education_identity_active
    ON user_education (user_identity_id, deleted_at, archived);

CREATE TABLE language (
    id UUID PRIMARY KEY,
    iso_code VARCHAR(16) NOT NULL UNIQUE,
    name VARCHAR(80) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL
);

CREATE TABLE user_language (
    id UUID PRIMARY KEY,
    user_identity_id UUID NOT NULL REFERENCES user_identity (id),
    language_id UUID NOT NULL REFERENCES language (id),
    proficiency VARCHAR(20) NOT NULL,
    visibility VARCHAR(20) NOT NULL DEFAULT 'PRIVATE',
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT uq_user_language_identity_language UNIQUE (user_identity_id, language_id),
    CONSTRAINT chk_user_language_proficiency CHECK (
        proficiency IN ('A1', 'A2', 'B1', 'B2', 'C1', 'C2', 'NATIVE')
    ),
    CONSTRAINT chk_user_language_visibility CHECK (
        visibility IN ('PRIVATE', 'ORGANIZATION', 'PROJECT')
    )
);

CREATE INDEX idx_user_language_identity_active
    ON user_language (user_identity_id, deleted_at, archived);

CREATE TABLE user_availability_history (
    id UUID PRIMARY KEY,
    user_identity_id UUID NOT NULL REFERENCES user_identity (id),
    status VARCHAR(30) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE,
    allocation_percent INTEGER,
    note VARCHAR(500),
    current_entry BOOLEAN NOT NULL DEFAULT TRUE,
    visibility VARCHAR(20) NOT NULL DEFAULT 'PRIVATE',
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_user_availability_status CHECK (
        status IN ('AVAILABLE', 'PARTIALLY_AVAILABLE', 'BUSY', 'UNAVAILABLE')
    ),
    CONSTRAINT chk_user_availability_dates CHECK (
        end_date IS NULL OR end_date >= start_date
    ),
    CONSTRAINT chk_user_availability_allocation CHECK (
        allocation_percent IS NULL OR (allocation_percent >= 0 AND allocation_percent <= 100)
    ),
    CONSTRAINT chk_user_availability_visibility CHECK (
        visibility IN ('PRIVATE', 'ORGANIZATION', 'PROJECT')
    )
);

CREATE INDEX idx_user_availability_identity_current
    ON user_availability_history (user_identity_id, current_entry, start_date);

CREATE TABLE user_professional_link (
    id UUID PRIMARY KEY,
    user_identity_id UUID NOT NULL REFERENCES user_identity (id),
    link_type VARCHAR(30) NOT NULL,
    label VARCHAR(120),
    url VARCHAR(500) NOT NULL,
    visibility VARCHAR(20) NOT NULL DEFAULT 'PRIVATE',
    archived BOOLEAN NOT NULL DEFAULT FALSE,
    deleted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT chk_user_prof_link_type CHECK (
        link_type IN ('WEBSITE', 'LINKEDIN', 'GITHUB', 'PORTFOLIO', 'OTHER')
    ),
    CONSTRAINT chk_user_prof_link_visibility CHECK (
        visibility IN ('PRIVATE', 'ORGANIZATION', 'PROJECT')
    )
);

CREATE INDEX idx_user_prof_link_identity_active
    ON user_professional_link (user_identity_id, deleted_at, archived);

-- Seed catalogue initial des compétences (PRO-002)
INSERT INTO skill (id, code, name, category, custom, created_at) VALUES
    ('11111111-1111-4111-8111-111111111001', 'JAVA', 'Java', 'BACKEND', FALSE, TIMESTAMPTZ '2026-12-06T00:00:00Z'),
    ('11111111-1111-4111-8111-111111111002', 'SPRING_BOOT', 'Spring Boot', 'BACKEND', FALSE, TIMESTAMPTZ '2026-12-06T00:00:00Z'),
    ('11111111-1111-4111-8111-111111111003', 'POSTGRESQL', 'PostgreSQL', 'DATABASE', FALSE, TIMESTAMPTZ '2026-12-06T00:00:00Z'),
    ('11111111-1111-4111-8111-111111111004', 'KEYCLOAK', 'Keycloak / OIDC', 'SECURITY', FALSE, TIMESTAMPTZ '2026-12-06T00:00:00Z'),
    ('11111111-1111-4111-8111-111111111005', 'DOCKER', 'Docker', 'DEVOPS', FALSE, TIMESTAMPTZ '2026-12-06T00:00:00Z'),
    ('11111111-1111-4111-8111-111111111006', 'TYPESCRIPT', 'TypeScript', 'FRONTEND', FALSE, TIMESTAMPTZ '2026-12-06T00:00:00Z'),
    ('11111111-1111-4111-8111-111111111007', 'REACT', 'React', 'FRONTEND', FALSE, TIMESTAMPTZ '2026-12-06T00:00:00Z'),
    ('11111111-1111-4111-8111-111111111008', 'ARCHITECTURE', 'Software Architecture', 'ARCHITECTURE', FALSE, TIMESTAMPTZ '2026-12-06T00:00:00Z'),
    ('11111111-1111-4111-8111-111111111009', 'SECURITY', 'Application Security', 'SECURITY', FALSE, TIMESTAMPTZ '2026-12-06T00:00:00Z'),
    ('11111111-1111-4111-8111-111111111010', 'PROJECT_MANAGEMENT', 'Project Management', 'DELIVERY', FALSE, TIMESTAMPTZ '2026-12-06T00:00:00Z');

-- Seed catalogue des langues ISO-639 (PRO-008)
INSERT INTO language (id, iso_code, name, created_at) VALUES
    ('22222222-2222-4222-8222-222222222001', 'fr', 'French', TIMESTAMPTZ '2026-12-06T00:00:00Z'),
    ('22222222-2222-4222-8222-222222222002', 'en', 'English', TIMESTAMPTZ '2026-12-06T00:00:00Z'),
    ('22222222-2222-4222-8222-222222222003', 'es', 'Spanish', TIMESTAMPTZ '2026-12-06T00:00:00Z'),
    ('22222222-2222-4222-8222-222222222004', 'de', 'German', TIMESTAMPTZ '2026-12-06T00:00:00Z'),
    ('22222222-2222-4222-8222-222222222005', 'it', 'Italian', TIMESTAMPTZ '2026-12-06T00:00:00Z'),
    ('22222222-2222-4222-8222-222222222006', 'pt', 'Portuguese', TIMESTAMPTZ '2026-12-06T00:00:00Z'),
    ('22222222-2222-4222-8222-222222222007', 'ar', 'Arabic', TIMESTAMPTZ '2026-12-06T00:00:00Z'),
    ('22222222-2222-4222-8222-222222222008', 'zh', 'Chinese', TIMESTAMPTZ '2026-12-06T00:00:00Z');
