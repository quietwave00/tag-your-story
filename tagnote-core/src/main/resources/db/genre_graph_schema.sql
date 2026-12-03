-- Explicit offline schema, Oracle and H2. Apply once; never automatically on server startup.
CREATE TABLE mbg_lock (lock_id INTEGER PRIMARY KEY, owner VARCHAR(36), CONSTRAINT mbg_lock_one CHECK (lock_id = 1));
INSERT INTO mbg_lock (lock_id, owner) VALUES (1, NULL);
CREATE TABLE mbg_run (run_id VARCHAR(36) PRIMARY KEY, payload CLOB NOT NULL);
CREATE TABLE mbg_page (
    run_id VARCHAR(36) NOT NULL, mbid VARCHAR(36) NOT NULL, payload CLOB NOT NULL,
    CONSTRAINT mbg_page_pk PRIMARY KEY (run_id, mbid),
    CONSTRAINT mbg_page_run_fk FOREIGN KEY (run_id) REFERENCES mbg_run(run_id)
);
CREATE TABLE mbg_graph (
    graph_id VARCHAR(36) PRIMARY KEY, run_id VARCHAR(36) NOT NULL, collected_at VARCHAR(40) NOT NULL,
    full_scope INTEGER NOT NULL, interrupted INTEGER NOT NULL, diagnostics CLOB NOT NULL,
    CONSTRAINT mbg_graph_run_fk FOREIGN KEY (run_id) REFERENCES mbg_run(run_id)
);
CREATE INDEX mbg_graph_run_idx ON mbg_graph(run_id);
CREATE TABLE mbg_node (
    graph_id VARCHAR(36) NOT NULL, mbid VARCHAR(36) NOT NULL, name VARCHAR(1000) NOT NULL,
    page_state CLOB NOT NULL,
    CONSTRAINT mbg_node_pk PRIMARY KEY (graph_id, mbid),
    CONSTRAINT mbg_node_graph_fk FOREIGN KEY (graph_id) REFERENCES mbg_graph(graph_id)
);
CREATE TABLE mbg_edge (
    graph_id VARCHAR(36) NOT NULL, source_id VARCHAR(36) NOT NULL, target_id VARCHAR(36) NOT NULL,
    relation_type VARCHAR(16) NOT NULL,
    CONSTRAINT mbg_edge_pk PRIMARY KEY (graph_id, source_id, target_id, relation_type),
    CONSTRAINT mbg_edge_source_fk FOREIGN KEY (graph_id, source_id) REFERENCES mbg_node(graph_id, mbid),
    CONSTRAINT mbg_edge_target_fk FOREIGN KEY (graph_id, target_id) REFERENCES mbg_node(graph_id, mbid),
    CONSTRAINT mbg_edge_type_ck CHECK (relation_type IN ('SUBGENRE','INFLUENCES','FUSION'))
);
CREATE INDEX mbg_edge_target_idx ON mbg_edge(graph_id, target_id);
CREATE TABLE mbg_evidence (
    graph_id VARCHAR(36) NOT NULL, source_id VARCHAR(36) NOT NULL, target_id VARCHAR(36) NOT NULL,
    relation_type VARCHAR(16) NOT NULL, page_id VARCHAR(36) NOT NULL,
    page_url VARCHAR(2048) NOT NULL, raw_label VARCHAR(128) NOT NULL, collected_at VARCHAR(40) NOT NULL,
    CONSTRAINT mbg_evidence_pk PRIMARY KEY (graph_id, source_id, target_id, relation_type, page_id, raw_label, collected_at),
    CONSTRAINT mbg_evidence_edge_fk FOREIGN KEY (graph_id, source_id, target_id, relation_type)
        REFERENCES mbg_edge(graph_id, source_id, target_id, relation_type),
    CONSTRAINT mbg_evidence_page_fk FOREIGN KEY (graph_id, page_id) REFERENCES mbg_node(graph_id, mbid)
);
CREATE INDEX mbg_evidence_page_idx ON mbg_evidence(graph_id, page_id);
