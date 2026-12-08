-- BR12: accounts and roles. Scope ids are plain foreign keys; each role has exactly its own scope.
CREATE TABLE accounts (
    id BIGSERIAL PRIMARY KEY,
    email VARCHAR(254) NOT NULL UNIQUE,
    password_hash VARCHAR(100),
    role VARCHAR(20) NOT NULL,
    resident_id BIGINT REFERENCES residents (id),
    subfleet_id BIGINT REFERENCES subfleets (id),
    franchise_id BIGINT REFERENCES franchises (id),
    activation_token_hash VARCHAR(64) UNIQUE,
    activation_expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    -- Only the six documented demonstration accounts; alocar.demo.password is applied to these alone.
    demo BOOLEAN NOT NULL DEFAULT false,
    -- Optimistic lock: concurrent activations or invitations of the same account do not overwrite each other.
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT accounts_role_check CHECK (role IN ('RESIDENT', 'MANAGER', 'FRANCHISEE', 'FRANCHISOR')),
    CONSTRAINT accounts_scope_check CHECK (
        (role = 'RESIDENT' AND resident_id IS NOT NULL AND subfleet_id IS NULL AND franchise_id IS NULL)
        OR (role = 'MANAGER' AND subfleet_id IS NOT NULL AND resident_id IS NULL AND franchise_id IS NULL)
        OR (role = 'FRANCHISEE' AND franchise_id IS NOT NULL AND resident_id IS NULL AND subfleet_id IS NULL)
        OR (role = 'FRANCHISOR' AND resident_id IS NULL AND subfleet_id IS NULL AND franchise_id IS NULL))
);

CREATE UNIQUE INDEX accounts_one_manager_per_subfleet ON accounts (subfleet_id) WHERE role = 'MANAGER';
CREATE UNIQUE INDEX accounts_one_franchisee_per_franchise ON accounts (franchise_id) WHERE role = 'FRANCHISEE';
CREATE UNIQUE INDEX accounts_one_account_per_resident ON accounts (resident_id) WHERE role = 'RESIDENT';

-- Demonstration accounts (fictional). They have no password here; alocar.demo.password applies one at startup.
INSERT INTO accounts (email, role, demo) VALUES ('franqueador@alocar.demo', 'FRANCHISOR', true);

INSERT INTO accounts (email, role, franchise_id, demo)
SELECT 'franqueado.valedaria@alocar.demo', 'FRANCHISEE', id, true FROM franchises WHERE city = 'Vale da Ria';

INSERT INTO accounts (email, role, subfleet_id, demo)
SELECT 'gestor.acacias@alocar.demo', 'MANAGER', id, true FROM subfleets WHERE name = 'Residencial Quinta das Acácias';

-- Every existing resident gets an account without password; only the three residents seeded by V4 are
-- demonstration accounts, identified by the emails V6 gave them (a namesake who joined later is not one).
-- The others cannot log in until a password-reset flow exists.
INSERT INTO accounts (email, role, resident_id, demo)
SELECT email, 'RESIDENT', id,
       email IN ('tiago.mendes.1@exemplo.pt', 'rita.faria.2@exemplo.pt', 'hugo.pires.3@exemplo.pt')
FROM residents;
