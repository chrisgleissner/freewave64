package uk.gleissner.webstarter.voice

/** A pinned Vosk model for one selectable language. */
internal data class SpeechModel(val label: String, val name: String, val hash: String) {
    companion object {
        val ALL = listOf(
            SpeechModel("English", "vosk-model-small-en-us-0.15", "30f26242c4eb449f948e42cb302dd7a686cb29a3423a8367f99ff41780942498"),
            SpeechModel("Español", "vosk-model-small-es-0.42", "09b239888f633ef2f0b4e09736e3d9936acfd810bc65d53fad45261762c6511f"),
            SpeechModel("Français", "vosk-model-small-fr-0.22", "cabf6180e177eb9b3a9a9d43a437bd5e549f3a7d09525e5d69a3fed787be12ad"),
            SpeechModel("Deutsch", "vosk-model-small-de-0.15", "b7e53c90b1f0a38456f4cd62b366ecd58803cd97cd42b06438e2c131713d5e43"),
            SpeechModel("Italiano", "vosk-model-small-it-0.22", "9ec65e75861d1c6c2e457cccd932705340dcdf233f5b239f00733b4de0bf3267"),
            SpeechModel("Polski", "vosk-model-small-pl-0.22", "c4cd16498ea544f446f9e9a55cbd602b71cfe5a2b6f2b0834d81e1b6fce15f0d"),
            SpeechModel("Português", "vosk-model-small-pt-0.3", "6e1ce909032e1afa7a88e68a3d628ecafff302bdf195befab308826c395e93b7"),
            SpeechModel("Nederlands", "vosk-model-small-nl-0.22", "039811c3b829de64e4f123a9f684a53784005b212a346ac0b899dc7efce2ed0a")
        )
        val LABELS = ALL.map(SpeechModel::label).toTypedArray()
    }
}
