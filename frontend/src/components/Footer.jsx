import { BRAND_NAME } from "../config/brand";

function Footer() {
  const year = new Date().getFullYear();
  return (
    <footer className="site-footer">
      <div className="site-footer-inner">
        <div className="site-footer-brand">
          <strong>{BRAND_NAME}</strong>
          <p>AI mock interviews, coding rounds, and resume feedback for placement prep.</p>
        </div>
        <div className="site-footer-meta">
          <p>
            Built by <strong>Kartik Kumar</strong>
          </p>
          <p>
            Contact:{" "}
            <a href="mailto:interviewaiplatform.dev@gmail.com">interviewaiplatform.dev@gmail.com</a>
          </p>
          <p className="site-footer-copy">© {year} {BRAND_NAME}. All rights reserved.</p>
        </div>
      </div>
    </footer>
  );
}

export default Footer;
