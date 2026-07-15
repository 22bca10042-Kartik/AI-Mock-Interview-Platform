import { useState, useRef } from "react";
import { useNavigate } from "react-router-dom";
import { Upload, FileText, Search, MessageSquare, CheckCircle, AlertTriangle, Crown } from "lucide-react";
import AppLayout from "../components/AppLayout";
import AIReport from "../components/AIReport";
import { FeaturePageGate } from "../components/FeatureLock";
import { usePlanAccess } from "../hooks/usePlanAccess";
import { authFetch, readApiResponse } from "../services/api";

function Resume() {
  const { can, loading: planLoading, pro, owner } = usePlanAccess();
  const isProUser = !!(pro || owner);
  const navigate = useNavigate();
  const [file, setFile] = useState(null);
  const [result, setResult] = useState("");
  const [reportType, setReportType] = useState("resume");
  const [loading, setLoading] = useState(false);
  const [uploadSuccess, setUploadSuccess] = useState("");
  const [error, setError] = useState("");
  const [dragOver, setDragOver] = useState(false);
  const fileInputRef = useRef(null);

  const handleFile = (selectedFile) => {
    if (selectedFile && selectedFile.type === "application/pdf") {
      setFile(selectedFile);
      setUploadSuccess("");
      setError("");
    }
  };

  const uploadResume = async () => {
    if (!file) return;
    if (!localStorage.getItem("token")) {
      setError("Please log in to upload your resume.");
      return;
    }

    setLoading(true);
    setUploadSuccess("");
    setError("");
    const formData = new FormData();
    formData.append("email", localStorage.getItem("email"));
    formData.append("file", file);

    try {
      const response = await authFetch("/api/resume/upload", {
        method: "POST",
        body: formData,
      });
      const message = await readApiResponse(response);
      if (response.ok) {
        setUploadSuccess(message);
      } else {
        setError(message);
      }
    } catch {
      setError("Upload failed. Please try again.");
    }
    setLoading(false);
  };

  const analyzeResume = async () => {
    if (!localStorage.getItem("token")) {
      setError("Please log in to analyze your resume.");
      return;
    }

    setLoading(true);
    setResult("");
    setError("");
    setReportType("resume");
    const email = encodeURIComponent(localStorage.getItem("email") || "");
    try {
      const response = await authFetch(`/api/resume/analyze?email=${email}`);
      const data = await readApiResponse(response);
      if (response.ok) {
        setResult(data);
      } else {
        setError(data);
      }
    } catch {
      setError("Analysis failed. Please upload a resume first.");
    }
    setLoading(false);
  };

  const resumeInterview = async () => {
    if (!localStorage.getItem("token")) {
      setError("Please log in to generate questions.");
      return;
    }

    setLoading(true);
    setResult("");
    setError("");
    setReportType("questions");
    const email = encodeURIComponent(localStorage.getItem("email") || "");
    try {
      const response = await authFetch(`/api/resume/interview?email=${email}`);
      const data = await readApiResponse(response);
      if (response.ok) {
        setResult(data);
      } else {
        setError(data);
      }
    } catch {
      setError("Failed to generate interview questions. Please upload a resume first.");
    }
    setLoading(false);
  };

  return (
    <AppLayout>
      <FeaturePageGate allowed={can("resume")} featureKey="resume" loading={planLoading}>
      <div className="page-header">
        <span className="page-badge">
          <FileText size={12} />
          Resume
        </span>
        <h1>Resume Analyzer</h1>
        <p>
          {isProUser
            ? "Upload your resume for AI-powered analysis and personalized interview questions."
            : "Free plan: upload and analyze your resume. Interview questions from your resume are Career Pro only."}
        </p>
      </div>

      <div
        className={`upload-zone${dragOver ? " dragover" : ""}`}
        onClick={() => fileInputRef.current?.click()}
        onDragOver={(e) => { e.preventDefault(); setDragOver(true); }}
        onDragLeave={() => setDragOver(false)}
        onDrop={(e) => {
          e.preventDefault();
          setDragOver(false);
          handleFile(e.dataTransfer.files[0]);
        }}
      >
        <div className="upload-zone-icon">
          <Upload size={24} />
        </div>
        <h3>Drop your resume here</h3>
        <p>or click to browse — PDF files only</p>
        {file && <p className="file-name">{file.name}</p>}
        <input
          ref={fileInputRef}
          type="file"
          accept=".pdf"
          onChange={(e) => handleFile(e.target.files[0])}
        />
      </div>

      {uploadSuccess && (
        <div className="alert alert-success" style={{ marginBottom: "1.25rem" }}>
          <CheckCircle size={18} />
          {uploadSuccess}
        </div>
      )}

      {error && (
        <div className="alert alert-error" style={{ marginBottom: "1.25rem" }}>
          <AlertTriangle size={18} />
          {error}
        </div>
      )}

      <div className="action-buttons">
        <button onClick={uploadResume} disabled={!file || loading}>
          <Upload size={18} />
          Upload Resume
        </button>
        <button className="btn-secondary" onClick={analyzeResume} disabled={loading}>
          <Search size={18} />
          Analyze Resume
        </button>
        {isProUser ? (
          <button className="btn-secondary" onClick={resumeInterview} disabled={loading}>
            <MessageSquare size={18} />
            Generate Interview Questions
          </button>
        ) : (
          <button
            type="button"
            className="btn-secondary"
            onClick={() => navigate("/pricing")}
            title="Resume interview questions need Career Pro"
          >
            <Crown size={18} />
            Interview Qs — Pro
          </button>
        )}
      </div>

      {loading && !result && (
        <div className="empty-state">
          <div className="loader" />
          <p style={{ marginTop: "1rem", color: "var(--color-text-muted)" }}>
            {reportType === "questions"
              ? "Generating personalized interview questions..."
              : "Analyzing your resume..."}
          </p>
        </div>
      )}

      {result && !loading && (
        <AIReport content={result} type={reportType} />
      )}
      </FeaturePageGate>
    </AppLayout>
  );
}

export default Resume;
