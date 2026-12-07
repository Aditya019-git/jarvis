-- V3: Upgrade default Gemini model to gemini-3.5-flash-lite (gemini-2.5-flash retired for new keys)
UPDATE system_governance_config
SET default_gemini_model = 'gemini-3.5-flash-lite'
WHERE default_gemini_model = 'gemini-2.5-flash';
