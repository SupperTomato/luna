"""update-credits.py on copies of the app's credits list and the README."""

import importlib.util
import io
import shutil
import tempfile
import unittest
from contextlib import redirect_stdout
from pathlib import Path

HERE = Path(__file__).resolve().parent
ROOT = HERE.parents[1]
spec = importlib.util.spec_from_file_location("update_credits", HERE / "update-credits.py")
credits = importlib.util.module_from_spec(spec)
spec.loader.exec_module(credits)


class UpdateCreditsTest(unittest.TestCase):
    def setUp(self):
        self.dir = Path(tempfile.mkdtemp())
        self.addCleanup(shutil.rmtree, self.dir)
        credits.KOTLIN = self.dir / "SupportScreen.kt"
        credits.README = self.dir / "README.md"
        shutil.copy(ROOT / "shared/ui/src/commonMain/kotlin/dev/hermeskotlin/ui/settings/SupportScreen.kt", credits.KOTLIN)
        shutil.copy(ROOT / "README.md", credits.README)

    def run_with(self, contributors):
        path = self.dir / "contributors.txt"
        path.write_text("".join(f"{login}\n" for login in contributors), encoding="utf-8")
        with redirect_stdout(io.StringIO()):
            credits.main(path)
        return credits.KOTLIN.read_text(encoding="utf-8"), credits.README.read_text(encoding="utf-8")

    def test_no_one_new_changes_nothing(self):
        kotlin, readme = credits.KOTLIN.read_text(encoding="utf-8"), credits.README.read_text(encoding="utf-8")
        self.assertEqual((kotlin, readme), self.run_with([]))

    def test_a_new_contributor_is_added_once(self):
        kotlin, readme = self.run_with(["new-person"])
        self.assertIn('"new-person"', kotlin)
        self.assertIn("[new-person](https://github.com/new-person)", readme)
        self.assertEqual((kotlin, readme), self.run_with(["new-person"]))

    def test_the_maintainer_is_not_also_a_contributor(self):
        before = credits.README.read_text(encoding="utf-8")
        self.assertEqual(before, self.run_with(["SupperTomato", "suppertomato"])[1])

    def test_someone_whose_account_is_gone_is_not_credited(self):
        # GitHub gives no login for a deleted account, which jq prints as "null".
        kotlin, readme = self.run_with(["null"])
        self.assertNotIn('"null"', kotlin)
        self.assertNotIn("github.com/null", readme)


if __name__ == "__main__":
    unittest.main()
