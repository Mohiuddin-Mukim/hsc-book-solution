import { useState } from "react";
import { Link } from "react-router-dom";
import MediaUploader from "../components/MediaUploader";

export default function MediaLibraryPage() {
  const [id, setId] = useState("");
  const [type, setType] = useState<"questionVersion" | "solutionStep">(
    "questionVersion",
  );
  return (
    <div>
      <div className="page-head">
        <div>
          <span className="eyebrow">MEDIA ASSETS</span>
          <h1>Media Library</h1>
          <p>
            Upload, attach, reorder and detach figures used by question versions
            and solution steps.
          </p>
        </div>
      </div>
      <div className="grid media-workflow-grid">
        <section className="panel">
          <h2>How this library works</h2>
          <ol>
            <li>Choose the exact draft question version or solution step.</li>
            <li>
              Upload a JPEG, PNG or WebP image. The server validates and stores
              the asset.
            </li>
            <li>
              Attach it to the selected target; reorder or detach it below.
            </li>
            <li>
              Use descriptive alt text so figures remain accessible to students.
            </li>
          </ol>
          <p className="muted">
            Assets are managed through their attachment targets. The current
            backend does not expose a global unfiltered asset catalogue, so this
            screen does not pretend to offer global search, bulk tagging or
            orphan cleanup.
          </p>
        </section>
        <section className="panel">
          <h2>Open the correct editor</h2>
          <p>
            Question figures are normally managed from the Question Editor after
            saving a draft. Chapter content controls the question's placement,
            not its media.
          </p>
          <Link to="/content">Open Content Library</Link>
          <br />
          <Link to="/questions/new">Create a question</Link>
        </section>
      </div>
      <section className="panel">
        <h2>Attach media to an existing target</h2>
        <div className="filters two">
          <label>
            Target type
            <select
              value={type}
              onChange={(e) =>
                setType(e.target.value as "questionVersion" | "solutionStep")
              }
            >
              <option value="questionVersion">Question version</option>
              <option value="solutionStep">Solution step</option>
            </select>
          </label>
          <label>
            Target ID
            <input
              value={id}
              onChange={(e) => setId(e.target.value.trim())}
              placeholder="Paste target UUID"
            />
          </label>
        </div>
        {id ? (
          <MediaUploader targetType={type} targetId={id} />
        ) : (
          <p className="muted">
            Enter a target UUID to upload and attach media. A question ID is not
            the same as a question-version ID.
          </p>
        )}
      </section>
    </div>
  );
}
