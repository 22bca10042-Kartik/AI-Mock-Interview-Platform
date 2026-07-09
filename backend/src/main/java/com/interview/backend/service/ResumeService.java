package com.interview.backend.service;

import com.interview.backend.entity.Resume;
import com.interview.backend.repository.ResumeRepository;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ResumeService {

    @Autowired
    private ResumeRepository repository;

    @Autowired
    private AIService aiService;

    public void saveResume(String email, MultipartFile file) throws Exception {
        PDDocument document = PDDocument.load(file.getInputStream());
        PDFTextStripper stripper = new PDFTextStripper();
        String text = stripper.getText(document);
        document.close();

        Resume resume = new Resume();
        resume.setEmail(email);
        resume.setFileName(file.getOriginalFilename());
        resume.setResumeText(text);

        repository.save(resume);
    }

    public String analyzeResume(String email) {
        Resume resume = repository.findTopByEmailOrderByIdDesc(email).orElse(null);

        if (resume == null) {
            return "Please upload resume first.";
        }

        String prompt =
                "You are an expert career coach and ATS (Applicant Tracking System) specialist.\n" +
                "Analyze the following resume. Current year is 2026.\n\n" +
                "Resume text:\n" +
                "---\n" +
                resume.getResumeText() +
                "\n---\n\n" +
                "Generate a detailed resume analysis report in Markdown with EXACTLY these sections:\n\n" +
                "## Resume Score: X/10\n\n" +
                "## Executive Summary\n" +
                "(2-3 sentences on overall resume quality and job-readiness)\n\n" +
                "## Key Strengths\n" +
                "- (4-6 specific strengths with examples from the resume)\n\n" +
                "## Weak Areas\n" +
                "- (3-5 areas that need improvement)\n\n" +
                "## Missing Skills & Keywords\n" +
                "- (skills or keywords commonly expected but absent)\n\n" +
                "## ATS Optimization Tips\n" +
                "- (3-4 tips to improve ATS compatibility)\n\n" +
                "## Section-by-Section Feedback\n" +
                "### Experience\n" +
                "(brief feedback)\n" +
                "### Education\n" +
                "(brief feedback)\n" +
                "### Skills\n" +
                "(brief feedback)\n\n" +
                "## Recommended Improvements\n" +
                "1. (numbered list of 4-6 actionable improvements)\n\n" +
                "## Target Roles\n" +
                "- (2-3 job titles this resume is best suited for)\n\n" +
                "Rules:\n" +
                "- Use Markdown formatting.\n" +
                "- Be specific — reference actual content from the resume.\n" +
                "- Keep language clear and professional.\n" +
                "- Total length under 700 words.";

        return aiService.callAI(prompt);
    }

    public String generateResumeQuestions(String email) {
        Resume resume = repository.findTopByEmailOrderByIdDesc(email).orElse(null);

        if (resume == null) {
            return "Please upload resume first.";
        }

        String prompt =
                "You are a senior interviewer preparing personalized interview questions.\n" +
                "Based on the resume below, generate targeted interview questions.\n" +
                "Current year is 2026.\n\n" +
                "Resume text:\n" +
                "---\n" +
                resume.getResumeText() +
                "\n---\n\n" +
                "Generate a report in Markdown with EXACTLY these sections:\n\n" +
                "## Interview Preparation Guide\n" +
                "(2 sentences on what to focus on based on this resume)\n\n" +
                "## Technical Questions\n" +
                "1. (8-10 technical questions directly tied to skills/projects on the resume)\n\n" +
                "## Behavioral Questions\n" +
                "1. (5-6 STAR-method behavioral questions based on their experience)\n\n" +
                "## Project Deep-Dive Questions\n" +
                "1. (4-5 questions about specific projects mentioned)\n\n" +
                "## Resume Gap Questions\n" +
                "1. (3-4 questions an interviewer might ask about gaps or weaknesses)\n\n" +
                "## Tips for Answering\n" +
                "- (4-5 bullet points on how to best answer based on their background)\n\n" +
                "Rules:\n" +
                "- Number all questions.\n" +
                "- Make every question specific to THIS candidate's resume.\n" +
                "- Use Markdown formatting.\n" +
                "- No generic questions.";

        return aiService.callAI(prompt);
    }
}
