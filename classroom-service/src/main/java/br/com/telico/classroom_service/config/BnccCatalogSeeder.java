package br.com.telico.classroom_service.config;

import java.util.List;

import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import br.com.telico.classroom_service.model.BnccSkill;
import br.com.telico.classroom_service.repository.BnccSkillRepository;

@Configuration
public class BnccCatalogSeeder {

    @Bean
    ApplicationRunner seedBnccSkills(BnccSkillRepository repository) {
        return args -> {
            List<BnccSkill> defaults = List.of(
                    new BnccSkill("EF06MA07", "Mathematics", "MAT", "6th Grade", "Understand, compare and order fractions associated with parts of wholes and division results."),
                    new BnccSkill("EF07MA18", "Mathematics", "MAT", "7th Grade", "Solve and create problems representable by first-degree polynomial equations of the form ax + b = c."),
                    new BnccSkill("EF08MA07", "Mathematics", "MAT", "8th Grade", "Associate a first-degree linear equation with two unknowns to a straight line in the Cartesian plane."),
                    new BnccSkill("EF08MA08", "Mathematics", "MAT", "8th Grade", "Solve and create problems related to immediate contexts modeled by systems of two first-degree equations."),
                    new BnccSkill("EF09MA09", "Mathematics", "MAT", "9th Grade", "Understand factoring processes of algebraic expressions based on notable products."),
                    new BnccSkill("EF06LP04", "Languages", "POR", "6th Grade", "Analyze the function and inflections of nouns and adjectives and their agreement effects in texts."),
                    new BnccSkill("EF08LP04", "Languages", "POR", "8th Grade", "Use orthographic, grammatical and punctuation conventions when producing journalistic and opinion texts."),
                    new BnccSkill("EF09LP01", "Languages", "POR", "9th Grade", "Analyze the phenomenon of disinformation and compare multiple news sources critically."),
                    new BnccSkill("EF07CI06", "Natural Sciences", "SCI", "7th Grade", "Discuss and evaluate economic, cultural and social changes resulting from new technologies and simple machines."),
                    new BnccSkill("EF08CI01", "Natural Sciences", "SCI", "8th Grade", "Identify and classify different sources (renewable and non-renewable) and types of energy used in homes and communities."),
                    new BnccSkill("EF09CI03", "Natural Sciences", "SCI", "9th Grade", "Identify models describing the structure of matter and recognize their historical evolution."),
                    new BnccSkill("EF08HI01", "Human Sciences", "HIS", "8th Grade", "Identify key conceptual aspects of the Enlightenment and liberalism and discuss their relation to contemporary society."),
                    new BnccSkill("EF09HI05", "Human Sciences", "HIS", "9th Grade", "Identify processes of urbanization and modernization in twentieth-century Brazil."),
                    new BnccSkill("EF08GE05", "Human Sciences", "GEO", "8th Grade", "Apply concepts of State, nation, territory, government and country to understand global geopolitical conflicts.")
            );
            for (BnccSkill skill : defaults) {
                if (!repository.existsByCodeIgnoreCase(skill.getCode())) {
                    repository.save(skill);
                }
            }
        };
    }
}
