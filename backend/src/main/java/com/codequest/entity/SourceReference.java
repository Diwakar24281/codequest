package com.codequest.entity;

import jakarta.persistence.*;

@Entity
@Table(name = "source_references")
public class SourceReference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "material_id", nullable = false)
    private GeneratedMaterial material;

    @Column(name = "section_label", nullable = false, length = 120)
    private String sectionLabel;

    @Column(name = "citation_span", nullable = false, length = 120)
    private String citationSpan;

    @Column(name = "excerpt_text", nullable = false, columnDefinition = "TEXT")
    private String excerptText;

    public Long getId() { return id; }
    public GeneratedMaterial getMaterial() { return material; }
    public void setMaterial(GeneratedMaterial material) { this.material = material; }
    public String getSectionLabel() { return sectionLabel; }
    public void setSectionLabel(String sectionLabel) { this.sectionLabel = sectionLabel; }
    public String getCitationSpan() { return citationSpan; }
    public void setCitationSpan(String citationSpan) { this.citationSpan = citationSpan; }
    public String getExcerptText() { return excerptText; }
    public void setExcerptText(String excerptText) { this.excerptText = excerptText; }
}
