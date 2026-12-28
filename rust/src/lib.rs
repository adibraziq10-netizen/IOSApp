use jni::objects::{JClass, JString};
use jni::sys::jstring;
use jni::JNIEnv;

const WORDS: &[&str] = &[
    "aku", "akan", "ada", "adalah", "agar", "atau", "anda", "antar",
    "bagaimana", "baik", "bahwa", "belum", "benar", "bersama", "bisa",
    "buat", "dan", "dari", "dengan", "dia", "di", "dalam", "dapat",
    "hari", "halo", "harus", "ini", "itu", "juga", "jadi", "jika",
    "kamu", "kami", "karena", "ke", "kita", "lebih", "mereka", "mau",
    "memang", "menjadi", "menurut", "oleh", "pada", "saat", "saya",
    "sudah", "supaya", "tak", "telah", "tentang", "terima", "tidak",
    "untuk", "ya", "yang", "the", "and", "you", "your", "this",
    "that", "with", "have", "what", "when", "where", "hello", "thanks",
    "good", "great", "because", "their", "there", "they", "from"
];

fn correct_word(input: &str) -> String {
    let lower = input.to_lowercase();
    let corrected = match lower.as_str() {
        "teh" => "the",
        "adn" => "and",
        "taht" => "that",
        "wiht" => "with",
        "becuase" => "because",
        "dont" => "don't",
        "cant" => "can't",
        "wont" => "won't",
        "im" => "I'm",
        "ive" => "I've",
        "youre" => "you're",
        "thier" => "their",
        "yg" => "yang",
        "gk" | "ga" => "tidak",
        "ngga" | "engga" => "enggak",
        "ak" => "aku",
        _ => return input.to_string(),
    };

    if input.chars().next().map(|c| c.is_uppercase()).unwrap_or(false) {
        let mut chars = corrected.chars();
        match chars.next() {
            Some(first) => first.to_uppercase().collect::<String>() + chars.as_str(),
            None => corrected.to_string(),
        }
    } else {
        corrected.to_string()
    }
}

fn suggest_words(prefix: &str) -> String {
    let query = prefix.to_lowercase();
    if query.is_empty() {
        return String::new();
    }

    WORDS.iter()
        .filter(|word| word.starts_with(&query) && **word != query)
        .take(3)
        .copied()
        .collect::<Vec<_>>()
        .join("\u{001f}")
}

fn read_string(env: &mut JNIEnv, value: JString) -> String {
    env.get_string(&value)
        .map(|s| s.to_string_lossy().into_owned())
        .unwrap_or_default()
}

#[no_mangle]
pub extern "system" fn Java_com_adib_iosify_RustCoreBridge_nativeCorrectWord(
    mut env: JNIEnv,
    _class: JClass,
    input: JString,
) -> jstring {
    let word = read_string(&mut env, input);
    env.new_string(correct_word(&word))
        .map(|value| value.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[no_mangle]
pub extern "system" fn Java_com_adib_iosify_RustCoreBridge_nativeSuggestWords(
    mut env: JNIEnv,
    _class: JClass,
    input: JString,
) -> jstring {
    let prefix = read_string(&mut env, input);
    env.new_string(suggest_words(&prefix))
        .map(|value| value.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn autocorrect_handles_common_typos() {
        assert_eq!(correct_word("teh"), "the");
        assert_eq!(correct_word("Adn"), "And");
        assert_eq!(correct_word("aku"), "aku");
    }

    #[test]
    fn suggestions_match_prefix() {
        assert!(suggest_words("ka").contains("kamu"));
        assert!(suggest_words("xyz").is_empty());
    }
}
