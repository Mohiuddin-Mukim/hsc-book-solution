import { Link } from "react-router-dom";
import { authStore } from "../auth/authStore";
import AnalyticsOverview from "../components/AnalyticsOverview";
export default function DashboardPage() {
  return (
    <div>
      <div className="page-head">
        <div>
          <span className="eyebrow">OVERVIEW</span>
          <h1>Editorial Dashboard</h1>
          <p>One workspace for content creation, review and publication.</p>
        </div>
        <Link className="primary" to="/questions/new">
          + Create question
        </Link>
      </div>
      <div className="cards">
        {authStore.has("ANALYTICS_READ") && <AnalyticsOverview />}
        <div className="stat-card">
          <span className="icon">Q</span>
          <strong>Question authoring</strong>
          <p>Create structured questions, formulas and solution steps.</p>
          <Link to="/content">Open library →</Link>
        </div>
        <div className="stat-card">
          <span className="icon">R</span>
          <strong>Review queue</strong>
          <p>Approve, request changes and publish with audit history.</p>
          <Link to="/review">Open review →</Link>
        </div>
        <div className="stat-card">
          <span className="icon">M</span>
          <strong>Media</strong>
          <p>Attach multiple figures to questions and exact solution steps.</p>
          <Link to="/media">Manage media →</Link>
        </div>
        {authStore.has("AUDIT_READ") && <Link className="stat-card" to="/audit" aria-label="Open audit log">
          <span className="icon">A</span>
          <strong>Audit Ready</strong>
          <p>View who changed what, when, and which records were affected.</p>
          <span>Open audit log →</span>
        </Link>}
      </div>
    </div>
  );
}
