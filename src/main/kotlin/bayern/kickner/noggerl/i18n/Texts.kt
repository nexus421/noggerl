package bayern.kickner.noggerl.i18n

import bayern.kickner.noggerl.config.Language

/**
 * Every text of the website. One object per language implements it, so a missing translation does not compile. Views
 * and routes never contain a text of their own.
 */
interface Texts {
    /** Value of the `lang` attribute. */
    val htmlLang: String

    /** Headline of the start page. */
    val headline: String

    /** The slogan. */
    val tagline: String

    /** Name of the fanned cards for screen readers. */
    val hand: String

    /** Heading of the list. */
    val allRecipes: String

    /** Placeholder of the search field. */
    val searchHint: String

    /** Button of the search, only visible without script. */
    val search: String

    /** Filter without a tag. */
    val allTags: String

    /** Filter for favourites. */
    val trumps: String

    /** The search has no result. */
    val nothingFound: String

    /** There is no recipe at all. */
    val noRecipesYet: String

    /** Button and title of the empty form. */
    val newRecipe: String

    /** Button and title of the filled form. */
    val edit: String

    /** Link back to the list. */
    val backToAll: String

    /** Label next to the number. */
    val servings: String

    /** Button for one serving less. */
    val fewer: String

    /** Button for one serving more. */
    val more: String

    /** Label of the preparation time. */
    val preparation: String

    /** Label of the cooking time. */
    val cooking: String

    /** Heading of the ingredient list. */
    val ingredients: String

    /** Heading of the steps. */
    val steps: String

    /** Heading of the notes. */
    val notes: String

    /** Label before the source. */
    val source: String

    /** Below the last step. */
    val done: String

    /** Switch for the wake lock. */
    val keepScreenOn: String

    /** Button that makes a recipe a favourite. */
    val addTrump: String

    /** Button that takes the favourite back. */
    val removeTrump: String

    /** Label of the title. */
    val formTitle: String

    /** Label of the description. */
    val formDescription: String

    /** Label of the known tags. */
    val formTags: String

    /** Label of the field for new tags. */
    val formNewTags: String

    /** Label of the amount. */
    val formAmount: String

    /** Label of the unit. */
    val formUnit: String

    /** Label of the ingredient name. */
    val formIngredient: String

    /** Label of the note of an ingredient. */
    val formNote: String

    /** Placeholder of a step. */
    val formStep: String

    /** Label of the source. */
    val formSource: String

    /** Title of the photo field. */
    val photo: String

    /** How to choose a photo. */
    val photoHint: String

    /** Button for another ingredient. */
    val addIngredient: String

    /** Button for another step. */
    val addStep: String

    /** Button that removes a row. */
    val remove: String

    /** Button that moves a row up. */
    val moveUp: String

    /** Button that moves a row down. */
    val moveDown: String

    /** Button that stores the form. */
    val save: String

    /** Link out of the form. */
    val cancel: String

    /** Button that moves a recipe to the trash. */
    val toTrash: String

    /** Title of the trash and link to it. */
    val trash: String

    /** The trash has nothing in it. */
    val trashEmpty: String

    /** Button that brings a recipe back. */
    val restore: String

    /** Button that deletes a recipe for good. */
    val purge: String

    /** Next to the sign-out button. Tells an editor from a reader. */
    fun greeting(canEdit: Boolean): String

    /** Button that ends the session. */
    val signOut: String

    /** Message after signing out. */
    val signedOut: String

    /** Link to the identity provider. */
    val signIn: String

    /** The provider does not let the user in. */
    val noAccess: String

    /** Sign-in went wrong for another reason. */
    val signInFailed: String

    /** A change without a valid session. Also shown inside the form, so it names the other tab. */
    val sessionExpired: String

    /** The script could not reach the server. */
    val errorNotSaved: String

    /** Unknown page or recipe. */
    val notFound: String

    /** Missing edit right. */
    val forbidden: String

    /** Error on the server. */
    val unexpected: String

    /** The request is bigger than allowed. */
    val tooLarge: String

    /** The title is missing. */
    val errorTitle: String

    /** The servings are no valid number. */
    val errorServings: String

    /** A time is no valid number. */
    val errorMinutes: String

    /** The upload is no readable photo. */
    val errorPhoto: String

    /** The photo has too many pixels. */
    val errorPhotoSize: String

    /** Units offered in the form. */
    val units: List<String>

    /** The amount in ingredient [row] (counted from 1) is missing or no number. */
    fun errorAmount(row: Int): String

    /** Ingredient [row] (counted from 1) has no name or no unit. */
    fun errorIngredient(row: Int): String

    /** A duration such as `1 h 30 min`. */
    fun minutes(total: Int): String {
        val hours = total / 60
        val rest = total % 60
        return listOfNotNull("$hours h".takeIf { hours > 0 }, "$rest min".takeIf { rest > 0 || hours == 0 }).joinToString(" ")
    }
}

/** The texts for [language]. */
fun textsFor(language: Language): Texts = when (language) {
    Language.DE -> TextsDe
    Language.EN -> TextsEn
}
