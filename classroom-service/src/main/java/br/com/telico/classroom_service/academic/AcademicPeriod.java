package br.com.telico.classroom_service.academic;

import jakarta.persistence.*;
import java.time.LocalDate;

@Entity
@Table(name = "academic_periods", uniqueConstraints = @UniqueConstraint(columnNames = {"school_year", "name"}))
public class AcademicPeriod {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "school_year", nullable = false)
    private int schoolYear;
    @Column(nullable = false, length = 80)
    private String name;
    @Column(nullable = false)
    private LocalDate startsOn;
    @Column(nullable = false)
    private LocalDate endsOn;

    protected AcademicPeriod() {}

    AcademicPeriod(int schoolYear, String name, LocalDate startsOn, LocalDate endsOn) {
        this.schoolYear = schoolYear;
        this.name = name;
        this.startsOn = startsOn;
        this.endsOn = endsOn;
    }

    public Long getId() { return id; }
    public int getSchoolYear() { return schoolYear; }
    public String getName() { return name; }
    public LocalDate getStartsOn() { return startsOn; }
    public LocalDate getEndsOn() { return endsOn; }
}
