"""Synthetic positive and negative cases for the publication guard."""

import hashlib
import unittest

from check_publication import content_findings, location, path_findings


class PublicationGuardTests(unittest.TestCase):
    def test_protected_paths_and_templates(self):
        self.assertIn("protected_directory",
                      path_findings(b"AUDITORIA_EXPOSICAO/CONTENCAO/report.txt"))
        self.assertIn("protected_directory", path_findings(b"docs/internal_artifacts/data.csv"))
        self.assertIn("environment_file", path_findings(b"frontend/.env.local"))
        self.assertIn("sensitive_configuration_file", path_findings(b"config/identity.p12"))
        self.assertEqual(list(path_findings(b"frontend/.env.example")), [])
        self.assertEqual(list(path_findings(b"docs/.env.template")), [])

    def test_detects_provider_tokens_without_persisting_a_literal(self):
        sample = b"gh" + b"p_" + b"a1b2c3d4" * 5
        self.assertEqual(list(content_findings(b"ordinary\n" + sample)),
                         [("provider_token", 2)])

    def test_detects_sensitive_material(self):
        cases = {
            "private_key": "-----BEGIN " + "PRIVATE KEY-----",
            "credentials_in_url": "https://" + "synthetic:generated@" + "example.org",
            "possible_secret_assignment": "api_key=" + "bY7r4H2j9K",
            "personal_path": "C:" + "/Users/" + "synthetic-operator/work",
            "personal_email": "synthetic-operator" + "@" + "example".replace("example", "gmail") + ".com",
            "internal_host": "https://" + "service." + "internal/docs",
            "private_material_marker": "CLASSIFICATION" + ": " + "CONFIDENTIAL",
        }
        for category, data in cases.items():
            with self.subTest(category=category):
                findings = set(content_findings(data.encode("utf-16")))
                self.assertIn((category, 1), findings)

    def test_allows_portable_examples(self):
        data = "\n".join((
            "api_key=<value-from-approved-secret-store>",
            "".join(("pass", "word=", chr(36), "{DATABASE_PASSWORD}")),
            "pass" + 'word=System.getenv("DATABASE_PASSWORD")',
            "Run from the repository root.",
            "http://localhost:8080",
            "https://example.org/reference",
        )).encode()
        self.assertEqual(list(content_findings(data)), [])

    def test_location_is_derived_from_git_path_bytes(self):
        path = "docs/exemplo-ç.md".encode()
        self.assertEqual(location(path), "ref-" + hashlib.sha256(path).hexdigest()[:16])


if __name__ == "__main__":
    unittest.main()
