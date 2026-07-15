import { useState } from "react";
import { useNavigate } from "react-router-dom";
import AppLayout from "../components/AppLayout";
import { FeaturePageGate } from "../components/FeatureLock";
import { usePlanAccess } from "../hooks/usePlanAccess";
import { authFetch, readApiResponse } from "../services/api";

function CompanyPack() {
  const navigate = useNavigate();
  const { can, loading: planLoading } = usePlanAccess();
  const [company, setCompany] = useState("Google");
  const [role, setRole] = useState("Software Engineer");
  const [difficulty, setDifficulty] = useState("Medium");
  const [questions, setQuestions] = useState("");
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");

  const generate = async () => {
    setError("");
    setLoading(true);
    setQuestions("");
    try {
      const res = await authFetch("/api/company-pack/generate", {
        method: "POST",
        body: JSON.stringify({ company, role, difficulty }),
      });
      if (res.status === 402) {
        setError(await readApiResponse(res));
        return;
      }
      if (!res.ok) {
        setError(await readApiResponse(res));
        return;
      }
      const data = await res.json();
      setQuestions(data.questions || "");
    } catch (e) {
      setError(e.message || "Failed to generate pack");
    } finally {
      setLoading(false);
    }
  };

  return (
    <AppLayout>
      <FeaturePageGate allowed={can("companyPack")} featureKey="companyPack" loading={planLoading}>
        <div className="company-pack-page">
          <h1>Company Interview Pack</h1>
          <p className="company-pack-sub">
            Career Pro feature — generate company-style interview questions (Amazon, Google, TCS, and more).
          </p>

          <div className="company-pack-form">
            <label>
              Company
              <input value={company} onChange={(e) => setCompany(e.target.value)} placeholder="e.g. Amazon" />
            </label>
            <label>
              Role
              <input value={role} onChange={(e) => setRole(e.target.value)} placeholder="e.g. SDE" />
            </label>
            <label>
              Difficulty
              <select value={difficulty} onChange={(e) => setDifficulty(e.target.value)}>
                <option>Easy</option>
                <option>Medium</option>
                <option>Hard</option>
              </select>
            </label>
            <button type="button" onClick={generate} disabled={loading}>
              {loading ? "Generating..." : "Generate pack"}
            </button>
          </div>

          {error && (
            <div className="pricing-error">
              {error}{" "}
              <button type="button" className="linkish" onClick={() => navigate("/pricing")}>
                View pricing
              </button>
            </div>
          )}

          {questions && <pre className="company-pack-output">{questions}</pre>}
        </div>
      </FeaturePageGate>
    </AppLayout>
  );
}

export default CompanyPack;
