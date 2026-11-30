// port-lint: tests ../tests/version-numbers.rs
package io.github.kotlinmania.textwrap

// test_readme_deps: unported — uses Rust `version_sync::assert_markdown_deps_updated!` reading Cargo.toml at compile/test time.
// test_changelog: unported — uses Rust `version_sync::assert_contains_regex!` against Cargo.toml crate `{version}`.
// test_html_root_url: unported — uses Rust `version_sync::assert_html_root_url_updated!` checking `#![doc(html_root_url)]` in `src/lib.rs`.
// test_dependency_graph: unported — uses Rust `version_sync::assert_contains_regex!` checking SVG URL `{version}` in `src/lib.rs`.
